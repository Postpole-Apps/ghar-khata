package com.postpole.gharkhata.ui.month

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Draws the household payday card on a plain [Canvas]: one PNG (about 1080 px wide, at most
 * [MAX_PNG_HEIGHT] px tall) or a paginated PDF. Uses the light branded palette of [BillImageRenderer]
 * on purpose (readable in WhatsApp whatever the in-app theme is).
 *
 * Shrink rule (PNG): provider blocks are drawn at scale 1 when everything fits in 4096 px; otherwise the
 * blocks (text and spacing together) are scaled down by `k = (4096 - fixed) / (n * BLOCK_H)`. Below
 * [MIN_PNG_SCALE] (text would drop under a readable size) [pngScale] returns null and the caller shares
 * the PDF instead. PDF pages are A4 (595 x 842 pt) at a fixed scale, never shrunk; extra pages are added.
 */
object HouseholdBillImageRenderer {
    const val MAX_PNG_HEIGHT = 4096
    const val MIN_PNG_SCALE = 0.55f

    private const val PDF_W = 595
    private const val PDF_H = 842

    private const val HEADER_H = 200f
    private const val BLOCK_H = 150f
    private const val TOP_GAP = 24f
    private const val TOTAL_H = 140f
    private const val FOOTER_H = 190f
    private const val PAD = 56f
    private const val BLOCK_GAP = 10f

    /** Scale for provider blocks so [blockCount] fit in [MAX_PNG_HEIGHT] at [width], or null if too small to read. */
    fun pngScale(blockCount: Int, width: Int = 1080, extra: Float = 0f): Float? {
        val s = width / BASE
        val avail = MAX_PNG_HEIGHT / s - HEADER_H - TOP_GAP - TOTAL_H - FOOTER_H - extra
        val k = min(1f, avail / (blockCount * BLOCK_H))
        return if (k < MIN_PNG_SCALE) null else k
    }

    fun pngHeight(blockCount: Int, scale: Float, width: Int = 1080, extra: Float = 0f): Int =
        ((HEADER_H + TOP_GAP + blockCount * BLOCK_H * scale + TOTAL_H + FOOTER_H + extra) * (width / BASE)).toInt()

    /** Room the Pro greeting takes (first page), 0 when unset. */
    fun greetingHeight(data: HouseholdBillCardData): Float = if (data.greeting != null) BillImageRenderer.GREETING_H else 0f

    /** Room the Pro footer takes (last page), 0 when unset. */
    fun footerHeight(data: HouseholdBillCardData): Float = if (data.personalFooter != null) BillImageRenderer.PERSONAL_FOOTER_H else 0f

    /** Extra height of a single-page card (PNG) for the greeting and footer. */
    fun extraHeight(data: HouseholdBillCardData): Float = greetingHeight(data) + footerHeight(data)

    /** Null when the card cannot fit [MAX_PNG_HEIGHT] at a readable size (share the PDF instead). */
    fun toBitmap(data: HouseholdBillCardData, width: Int = 1080): Bitmap? {
        val extra = extraHeight(data)
        val k = pngScale(data.blocks.size, width, extra) ?: return null
        val bitmap = Bitmap.createBitmap(width, pngHeight(data.blocks.size, k, width, extra), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = width / BASE
        canvas.scale(s, s)
        canvas.drawColor(BillImageRenderer.SURFACE)
        drawPage(canvas, data, data.title, data.blocks, k, first = true, last = true)
        return bitmap
    }

    /**
     * How many provider blocks go on each PDF page. Always at least one page; the last has the total + footer.
     * [greetingH] is reserved on the first page and [footerH] on the last (0 when the Pro lines are unset).
     */
    fun paginate(blockCount: Int, greetingH: Float = 0f, footerH: Float = 0f): List<Int> {
        val pageH = PDF_H / (PDF_W / BASE)
        val pages = mutableListOf<Int>()
        var remaining = blockCount
        while (true) {
            val g = if (pages.isEmpty()) greetingH else 0f
            val lastCap = ((pageH - HEADER_H - TOP_GAP - g - TOTAL_H - FOOTER_H - footerH) / BLOCK_H).toInt()
            if (remaining <= lastCap) break
            val cap = ((pageH - HEADER_H - TOP_GAP - g) / BLOCK_H).toInt()
            val take = min(cap, remaining)
            pages += take
            remaining -= take
        }
        pages += max(remaining, 0)
        return pages
    }

    fun writePdf(data: HouseholdBillCardData, out: OutputStream) {
        val doc = PdfDocument()
        try {
            val counts = paginate(data.blocks.size, greetingHeight(data), footerHeight(data))
            var from = 0
            counts.forEachIndexed { i, count ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PDF_W, PDF_H, i + 1).create())
                val s = PDF_W / BASE
                page.canvas.scale(s, s)
                page.canvas.drawColor(BillImageRenderer.SURFACE)
                drawPage(
                    page.canvas, data, if (i == 0) data.title else data.continuedTitle,
                    data.blocks.subList(from, from + count), 1f, first = i == 0, last = i == counts.lastIndex,
                )
                from += count
                doc.finishPage(page)
            }
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }

    private const val BASE = BillImageRenderer.BASE_WIDTH

    private fun paint(color: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textAlign = align
        }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Draws in the 1080-wide base space (the caller has already scaled the canvas). */
    private fun drawPage(
        canvas: Canvas, data: HouseholdBillCardData, header: String, blocks: List<HouseholdCardBlock>, k: Float, first: Boolean, last: Boolean,
    ) {
        val w = BASE
        canvas.drawRoundRect(RectF(0f, -64f, w, HEADER_H), 64f, 64f, fill(BillImageRenderer.HERO))
        canvas.drawText(header.ellipsize(34), PAD, 118f, paint(BillImageRenderer.ON_HERO, 52f, bold = true))

        var y = HEADER_H + TOP_GAP
        if (first) {
            data.greeting?.let {
                BillImageRenderer.drawFitted(canvas, it, PAD, y + 36f, BillImageRenderer.INK, 38f, w - 2 * PAD, bold = true)
                y += BillImageRenderer.GREETING_H
            }
        }
        for (b in blocks) {
            canvas.save()
            canvas.translate(0f, y)
            canvas.scale(k, k)
            drawBlock(canvas, b, w / k)
            canvas.restore()
            y += BLOCK_H * k
        }
        if (!last) return
        // Grand total on the lime highlight.
        canvas.drawRoundRect(RectF(PAD / 2, y + 8f, w - PAD / 2, y + TOTAL_H - 12f), 36f, 36f, fill(BillImageRenderer.LIME))
        canvas.drawText(
            data.grandTotal.ellipsize(44), PAD, y + TOTAL_H * 0.62f,
            paint(BillImageRenderer.ON_LIME, 40f, bold = true),
        )
        y += TOTAL_H
        canvas.drawText(data.footer, w / 2, y + 70f, paint(BillImageRenderer.INK_VARIANT, 32f, align = Paint.Align.CENTER))
        canvas.drawText(data.footerPlay, w / 2, y + 120f, paint(BillImageRenderer.INK_VARIANT, 28f, align = Paint.Align.CENTER))
        data.personalFooter?.let {
            BillImageRenderer.drawFitted(
                canvas, it, w / 2, y + 180f, BillImageRenderer.INK, 32f, w - 2 * PAD, align = Paint.Align.CENTER,
            )
        }
    }

    private fun drawBlock(canvas: Canvas, b: HouseholdCardBlock, w: Float) {
        canvas.drawRoundRect(
            RectF(PAD / 2, 0f, w - PAD / 2, BLOCK_H - BLOCK_GAP), 36f, 36f, fill(BillImageRenderer.CARD),
        )
        canvas.drawText(b.name.ellipsize(22), PAD, 62f, paint(BillImageRenderer.INK, 44f, bold = true))
        canvas.drawText(b.dueText, w - PAD, 62f, paint(BillImageRenderer.INK, 46f, bold = true, align = Paint.Align.RIGHT))
        canvas.drawText(b.typeLabel.ellipsize(16), PAD, 110f, paint(BillImageRenderer.INK_VARIANT, 30f))
        b.paidStamp?.let {
            canvas.drawText(it.ellipsize(34), w - PAD, 110f, paint(BillImageRenderer.SAFFRON, 28f, bold = true, align = Paint.Align.RIGHT))
        }
    }

    private fun String.ellipsize(max: Int) = if (length <= max) this else take(max - 1) + "…"
}
