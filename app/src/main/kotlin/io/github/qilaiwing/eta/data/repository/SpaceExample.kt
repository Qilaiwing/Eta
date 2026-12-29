package io.github.qilaiwing.eta.data.repository

/**
 * 内置示例空间：一个计数器 + 备忘输入，演示空间状态持久化闭环——
 * 改完关掉空间再打开，数字与备忘都还在（状态经 JS 桥写入 Room）。
 * 页面只用内联样式/脚本与宿主注入的主题变量，符合空间沙箱的离线策略。
 * 文案随页面走英文短句，避免为示例页再维护三语资源；标题走字符串资源。
 */
internal object SpaceExample {
    const val initialStateJson = """{"count":0,"note":""}"""

    val html: String = """
        <!DOCTYPE html>
        <html>
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>
          body { margin:0; padding:24px 20px; font-family:sans-serif;
                 background:var(--eta-bg,#fff); color:var(--eta-text,#111); }
          h1 { font-size:20px; margin:0 0 8px; }
          p { color:var(--eta-muted,#666); font-size:14px; line-height:1.5; }
          .count { font-size:56px; font-weight:700; text-align:center; margin:28px 0 8px; }
          .row { display:flex; gap:12px; justify-content:center; margin:16px 0 28px; }
          button { font-size:16px; padding:10px 22px; border:0; border-radius:999px;
                   background:var(--eta-accent,#3b82f6); color:#fff; }
          button.ghost { background:var(--eta-surface,#eee); color:var(--eta-text,#111); }
          label { font-size:13px; color:var(--eta-muted,#666); display:block; margin-bottom:6px; }
          input { width:100%; box-sizing:border-box; font-size:16px; padding:12px;
                  border:1px solid var(--eta-border,#ddd); border-radius:12px;
                  background:var(--eta-surface,#f7f7f7); color:var(--eta-text,#111); }
        </style>
        </head>
        <body>
          <h1>Space counter</h1>
          <p>This is a built-in example space. Change the count or the note,
             leave, and come back — the state is saved with the space.</p>
          <div class="count" id="count">0</div>
          <div class="row">
            <button class="ghost" id="minus">−1</button>
            <button id="plus">+1</button>
            <button class="ghost" id="reset">Reset</button>
          </div>
          <label for="note">Note</label>
          <input id="note" type="text" placeholder="Type something…">
        <script>
          var state = (window.EtaSpace && EtaSpace.getState()) || {};
          if (typeof state.count !== 'number') state.count = 0;
          if (typeof state.note !== 'string') state.note = '';
          var countEl = document.getElementById('count');
          var noteEl = document.getElementById('note');
          function render() { countEl.textContent = String(state.count); }
          function save() { if (window.EtaSpace) EtaSpace.setState(state); }
          document.getElementById('plus').onclick = function () { state.count++; render(); save(); };
          document.getElementById('minus').onclick = function () { state.count--; render(); save(); };
          document.getElementById('reset').onclick = function () { state.count = 0; render(); save(); };
          noteEl.value = state.note;
          noteEl.oninput = function () { state.note = noteEl.value; save(); };
          render();
        </script>
        </body>
        </html>
    """.trimIndent()
}
