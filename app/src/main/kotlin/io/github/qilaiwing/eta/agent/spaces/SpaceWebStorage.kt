package io.github.qilaiwing.eta.agent.spaces

import android.os.Handler
import android.os.Looper
import android.webkit.WebStorage

/**
 * 删除空间时清理其 WebView DOM storage（localStorage 等）。
 *
 * 每空间 origin 为 https://<label>.eta.space.local（见
 * [SpaceHtmlDocument.hostFor]），删除空间行并不会自动清掉该 origin 的
 * DOM storage；不清的话同 id 空间重建（示例空间固定 id、备份恢复等）
 * 会读到旧页面的 localStorage 残留。UI 删除与工具 delete 两条路径
 * 在 [io.github.qilaiwing.eta.data.repository.SpaceRepository.delete]
 * 成功后都调用这里（工具层有 appContext 可达）。
 *
 * Android WebStorage 的 origin 格式为 scheme + host + port 组合
 * （如 https://www.example.com:443，与 getOrigins 的 key 一致），
 * 故带默认端口 443；再兜底删一次无端口形式，兼容不同内核的
 * origin 序列化，删不存在的 origin 无副作用。
 *
 * WebStorage 须在 UI 线程调用：工具删除跑在 Agent 线程，故统一
 * post 到主线程执行（异步清理，删除结果不等待它）。
 */
internal fun clearSpaceWebStorage(spaceId: String) {
    val host = SpaceHtmlDocument.hostFor(spaceId)
    Handler(Looper.getMainLooper()).post {
        runCatching {
            val storage = WebStorage.getInstance()
            storage.deleteOrigin("https://$host:443")
            storage.deleteOrigin("https://$host")
        }
    }
}
