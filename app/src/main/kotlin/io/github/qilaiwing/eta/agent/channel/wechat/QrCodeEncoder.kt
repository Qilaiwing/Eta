package io.github.qilaiwing.eta.agent.channel.wechat

/**
 * 最小 QR Code 编码器（字节模式、纠错等级 M、版本 1..10 自动选择）。
 *
 * 项目无现成二维码生成依赖，为在 App 内渲染微信登录二维码而实现；
 * 只覆盖登录 URL 这一用途（UTF-8 字节、上限约 213 字节），超出返回 null，
 * 调用方回退为展示链接文本。算法为 QR 规范的标准流程：
 * 数据码字 -> Reed-Solomon 纠错 -> 分块交织 -> 功能图形 -> 掩码（按行程惩罚择优）-> 格式/版本信息。
 */
internal object QrCodeEncoder {

    /** 二维码矩阵：[modules] 为行优先的深色标记，[size] 为边长模块数（不含静区）。 */
    class Matrix(val size: Int, private val modules: BooleanArray) {
        fun isDark(x: Int, y: Int): Boolean = modules[y * size + x]
    }

    // 纠错等级 M 的分块表：版本 -> (每块纠错码字数, [(块数, 每块数据码字数)...])
    private data class BlockSpec(val ecPerBlock: Int, val groups: List<Pair<Int, Int>>) {
        val dataCodewords: Int get() = groups.sumOf { (count, per) -> count * per }
    }

    private val BLOCK_TABLE_M: Map<Int, BlockSpec> = mapOf(
        1 to BlockSpec(10, listOf(1 to 16)),
        2 to BlockSpec(16, listOf(1 to 28)),
        3 to BlockSpec(26, listOf(1 to 44)),
        4 to BlockSpec(18, listOf(2 to 32)),
        5 to BlockSpec(24, listOf(2 to 43)),
        6 to BlockSpec(16, listOf(4 to 27)),
        7 to BlockSpec(18, listOf(4 to 31)),
        8 to BlockSpec(22, listOf(2 to 38, 2 to 39)),
        9 to BlockSpec(22, listOf(3 to 36, 2 to 37)),
        10 to BlockSpec(26, listOf(4 to 43, 1 to 44)),
    )

    private val ALIGNMENT_CENTERS: Map<Int, IntArray> = mapOf(
        1 to intArrayOf(),
        2 to intArrayOf(6, 18),
        3 to intArrayOf(6, 22),
        4 to intArrayOf(6, 26),
        5 to intArrayOf(6, 30),
        6 to intArrayOf(6, 34),
        7 to intArrayOf(6, 22, 38),
        8 to intArrayOf(6, 24, 42),
        9 to intArrayOf(6, 26, 46),
        10 to intArrayOf(6, 28, 50),
    )

    private val REMAINDER_BITS: Map<Int, Int> = mapOf(
        1 to 0, 2 to 7, 3 to 7, 4 to 7, 5 to 7, 6 to 7, 7 to 0, 8 to 0, 9 to 0, 10 to 0,
    )

    /** 编码文本；为空或超出版本 10-M 容量时返回 null。 */
    fun encode(text: String): Matrix? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty()) return null
        val version = (1..10).firstOrNull { v ->
            val spec = BLOCK_TABLE_M.getValue(v)
            val headerBits = 4 + if (v <= 9) 8 else 16
            headerBits + bytes.size * 8 <= spec.dataCodewords * 8
        } ?: return null
        val spec = BLOCK_TABLE_M.getValue(version)
        val dataCodewords = buildDataCodewords(bytes, version, spec)
        val finalBits = interleaveWithEc(dataCodewords, spec)
        return drawMatrix(version, finalBits)
    }

    private fun buildDataCodewords(bytes: ByteArray, version: Int, spec: BlockSpec): IntArray {
        val bits = BitBuffer()
        bits.append(0b0100, 4) // 字节模式
        bits.append(bytes.size, if (version <= 9) 8 else 16)
        bytes.forEach { bits.append(it.toInt() and 0xFF, 8) }
        val capacityBits = spec.dataCodewords * 8
        bits.append(0, minOf(4, capacityBits - bits.size)) // 终止符
        while (bits.size % 8 != 0) bits.append(0, 1)
        var pad = 0xEC
        while (bits.size < capacityBits) {
            bits.append(pad, 8)
            pad = pad xor 0xEC xor 0x11
        }
        return bits.toCodewords()
    }

    private fun interleaveWithEc(data: IntArray, spec: BlockSpec): BooleanArray {
        val blocks = mutableListOf<IntArray>()
        val ecBlocks = mutableListOf<IntArray>()
        var offset = 0
        for ((count, perBlock) in spec.groups) {
            repeat(count) {
                val block = data.copyOfRange(offset, offset + perBlock)
                offset += perBlock
                blocks += block
                ecBlocks += reedSolomon(block, spec.ecPerBlock)
            }
        }
        val out = BitBuffer()
        val maxData = blocks.maxOf { it.size }
        for (i in 0 until maxData) {
            for (block in blocks) {
                if (i < block.size) out.append(block[i], 8)
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) out.append(ec[i], 8)
        }
        return out.toBooleanArray()
    }

    // ---- Reed-Solomon over GF(256)，本原多项式 0x11D ----

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) GF_EXP[i] = GF_EXP[i - 255]
    }

    private fun gfMultiply(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else GF_EXP[GF_LOG[a] + GF_LOG[b]]

    private fun reedSolomon(data: IntArray, ecLength: Int): IntArray {
        // 生成多项式 ∏(x - α^i), i=0..ecLength-1，降幂排列且最高项系数为 1
        var generator = intArrayOf(1)
        for (i in 0 until ecLength) {
            val next = IntArray(generator.size + 1)
            for (j in generator.indices) {
                next[j] = next[j] xor generator[j]
                next[j + 1] = next[j + 1] xor gfMultiply(generator[j], GF_EXP[i])
            }
            generator = next
        }
        // 多项式除法：余数即纠错码字（降幂）
        val remainder = IntArray(ecLength)
        for (byte in data) {
            val factor = byte xor remainder[0]
            System.arraycopy(remainder, 1, remainder, 0, ecLength - 1)
            remainder[ecLength - 1] = 0
            for (j in 0 until ecLength) {
                remainder[j] = remainder[j] xor gfMultiply(generator[j + 1], factor)
            }
        }
        return remainder
    }

    // ---- 矩阵绘制 ----

    private fun drawMatrix(version: Int, dataBits: BooleanArray): Matrix {
        val size = version * 4 + 17
        var best: BooleanArray? = null
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            val modules = BooleanArray(size * size)
            val function = BooleanArray(size * size)
            drawFunctionPatterns(modules, function, size, version)
            placeData(modules, function, size, dataBits, version, mask)
            drawFormatInfo(modules, size, mask)
            if (version >= 7) drawVersionInfo(modules, size, version)
            val penalty = penaltyScore(modules, size)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                best = modules
            }
        }
        return Matrix(size, best!!)
    }

    private fun set(
        modules: BooleanArray,
        function: BooleanArray,
        size: Int,
        x: Int,
        y: Int,
        dark: Boolean,
    ) {
        if (x in 0 until size && y in 0 until size) {
            modules[y * size + x] = dark
            function[y * size + x] = true
        }
    }

    private fun drawFunctionPatterns(
        modules: BooleanArray,
        function: BooleanArray,
        size: Int,
        version: Int,
    ) {
        // 定时图形
        for (i in 0 until size) {
            set(modules, function, size, i, 6, i % 2 == 0)
            set(modules, function, size, 6, i, i % 2 == 0)
        }
        // 定位图形（含分隔区）
        drawFinder(modules, function, size, 3, 3)
        drawFinder(modules, function, size, size - 4, 3)
        drawFinder(modules, function, size, 3, size - 4)
        // 校正图形（避开与定位图形重叠的三个角）
        val centers = ALIGNMENT_CENTERS.getValue(version)
        for (cy in centers) {
            for (cx in centers) {
                val overlapsFinder = (cx == centers.first() && cy == centers.first()) ||
                    (cx == centers.last() && cy == centers.first()) ||
                    (cx == centers.first() && cy == centers.last())
                if (!overlapsFinder) drawAlignment(modules, function, size, cx, cy)
            }
        }
        // 格式信息占位（先标记为功能模块，掩码确定后填值）与暗模块
        for (i in 0..8) {
            if (i != 6) {
                set(modules, function, size, i, 8, false)
                set(modules, function, size, 8, i, false)
            }
        }
        for (i in 0 until 8) {
            set(modules, function, size, size - 1 - i, 8, false)
            set(modules, function, size, 8, size - 1 - i, false)
        }
        set(modules, function, size, 8, size - 8, true) // 暗模块
        // 版本信息占位
        if (version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    set(modules, function, size, size - 11 + j, i, false)
                    set(modules, function, size, i, size - 11 + j, false)
                }
            }
        }
    }

    private fun drawFinder(
        modules: BooleanArray,
        function: BooleanArray,
        size: Int,
        cx: Int,
        cy: Int,
    ) {
        for (dy in -4..4) {
            for (dx in -4..4) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                set(modules, function, size, cx + dx, cy + dy, dist != 2 && dist != 4)
            }
        }
    }

    private fun drawAlignment(
        modules: BooleanArray,
        function: BooleanArray,
        size: Int,
        cx: Int,
        cy: Int,
    ) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                set(modules, function, size, cx + dx, cy + dy, dist != 1)
            }
        }
    }

    private fun placeData(
        modules: BooleanArray,
        function: BooleanArray,
        size: Int,
        dataBits: BooleanArray,
        version: Int,
        mask: Int,
    ) {
        val totalBits = dataBits.size + (REMAINDER_BITS[version] ?: 0)
        var bitIndex = 0
        var upward = true
        var x = size - 1
        while (x >= 1) {
            if (x == 6) x = 5 // 跳过垂直定时列
            val ys = if (upward) (size - 1 downTo 0) else (0 until size)
            for (y in ys) {
                for (dx in 0..1) {
                    val cx = x - dx
                    if (function[y * size + cx]) continue
                    var dark = bitIndex < dataBits.size && dataBits[bitIndex]
                    bitIndex++
                    if (maskApplies(mask, cx, y)) dark = !dark
                    modules[y * size + cx] = dark
                }
            }
            upward = !upward
            x -= 2
        }
        check(bitIndex >= totalBits) { "QR data placement overflow" }
    }

    private fun maskApplies(mask: Int, x: Int, y: Int): Boolean = when (mask) {
        0 -> (x + y) % 2 == 0
        1 -> y % 2 == 0
        2 -> x % 3 == 0
        3 -> (x + y) % 3 == 0
        4 -> (x / 3 + y / 2) % 2 == 0
        5 -> (x * y) % 2 + (x * y) % 3 == 0
        6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
        else -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
    }

    private fun drawFormatInfo(modules: BooleanArray, size: Int, mask: Int) {
        // 纠错等级 M 的指示位为 00；5 位数据 + 10 位 BCH，再异或掩码 0x5412
        val data = mask // (0b00 shl 3) or mask
        var remainder = data
        repeat(10) {
            remainder = (remainder shl 1) xor if (remainder ushr 9 != 0) 0x537 else 0
        }
        val bits = ((data shl 10) or remainder) xor 0x5412
        fun bit(i: Int): Boolean = (bits ushr i) and 1 != 0
        // 第一份：环绕左上定位图形
        for (i in 0..5) modules[8 * size + i] = bit(i)
        modules[8 * size + 7] = bit(6)
        modules[8 * size + 8] = bit(7)
        modules[7 * size + 8] = bit(8)
        for (i in 9..14) modules[(14 - i) * size + 8] = bit(i)
        // 第二份：右上横排 + 左下竖排
        for (i in 0..7) modules[8 * size + (size - 1 - i)] = bit(i)
        for (i in 8..14) modules[(size - 15 + i) * size + 8] = bit(i)
        modules[(size - 8) * size + 8] = true // 暗模块
    }

    private fun drawVersionInfo(modules: BooleanArray, size: Int, version: Int) {
        var remainder = version
        repeat(12) {
            remainder = (remainder shl 1) xor if (remainder ushr 11 != 0) 0x1F25 else 0
        }
        val bits = (version shl 12) or remainder
        for (i in 0 until 18) {
            val dark = (bits ushr i) and 1 != 0
            modules[(i / 3) * size + (size - 11 + i % 3)] = dark
            modules[(size - 11 + i % 3) * size + (i / 3)] = dark
        }
    }

    /** 简化惩罚：行/列同色行程 + 深色比例偏离；足以在 8 种掩码间择优。 */
    private fun penaltyScore(modules: BooleanArray, size: Int): Int {
        var score = 0
        for (y in 0 until size) {
            var runColor = modules[y * size]
            var runLength = 1
            for (x in 1 until size) {
                if (modules[y * size + x] == runColor) {
                    runLength++
                } else {
                    if (runLength >= 5) score += runLength - 2
                    runColor = modules[y * size + x]
                    runLength = 1
                }
            }
            if (runLength >= 5) score += runLength - 2
        }
        for (x in 0 until size) {
            var runColor = modules[x]
            var runLength = 1
            for (y in 1 until size) {
                if (modules[y * size + x] == runColor) {
                    runLength++
                } else {
                    if (runLength >= 5) score += runLength - 2
                    runColor = modules[y * size + x]
                    runLength = 1
                }
            }
            if (runLength >= 5) score += runLength - 2
        }
        val darkCount = modules.count { it }
        val percent = darkCount * 100 / (size * size)
        score += kotlin.math.abs(percent - 50) / 5 * 10
        return score
    }

    private class BitBuffer {
        private val bits = mutableListOf<Boolean>()
        val size: Int get() = bits.size

        fun append(value: Int, length: Int) {
            for (i in length - 1 downTo 0) {
                bits += (value ushr i) and 1 != 0
            }
        }

        fun toCodewords(): IntArray {
            val out = IntArray(bits.size / 8)
            for (i in out.indices) {
                var byte = 0
                for (j in 0 until 8) {
                    byte = (byte shl 1) or if (bits[i * 8 + j]) 1 else 0
                }
                out[i] = byte
            }
            return out
        }

        fun toBooleanArray(): BooleanArray = BooleanArray(bits.size) { bits[it] }
    }
}
