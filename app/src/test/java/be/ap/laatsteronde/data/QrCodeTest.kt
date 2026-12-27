package be.ap.laatsteronde.data

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The QR code of a ticket must be readable by the same library that the scanner of the merchant uses (H6). */
class QrCodeTest {

    /** Draws the grid like a screen does: [scale] pixels per square, and a white border of [border] squares. */
    private fun render(matrix: BitMatrix, scale: Int = 6, border: Int = 4): Triple<IntArray, Int, Int> {
        val width = (matrix.width + 2 * border) * scale
        val height = (matrix.height + 2 * border) * scale
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            if (!matrix[x, y]) continue
            for (dy in 0 until scale) for (dx in 0 until scale) {
                pixels[((y + border) * scale + dy) * width + (x + border) * scale + dx] = 0xFF000000.toInt()
            }
        }
        return Triple(pixels, width, height)
    }

    private fun decode(pixels: IntArray, width: Int, height: Int): String {
        val source = RGBLuminanceSource(width, height, pixels)
        return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    }

    @Test
    fun theQrOfATicket_isReadBackAsTheSameText() {
        val text = pickupQrText("K7M3QX")
        val (pixels, width, height) = render(qrMatrix(text))

        assertEquals("LR:K7M3QX", decode(pixels, width, height))
    }

    @Test
    fun theScanner_getsBackTheCodeOfTheTicket() {
        repeat(50) {
            val code = newPickupCode()
            val (pixels, width, height) = render(qrMatrix(pickupQrText(code)))
            assertEquals(code, pickupCodeFromQr(decode(pixels, width, height)))
        }
    }

    @Test
    fun aSmallPicture_isStillReadable() {
        val (pixels, width, height) = render(qrMatrix(pickupQrText("K7M3QX")), scale = 3)

        assertEquals("LR:K7M3QX", decode(pixels, width, height))
    }

    @Test
    fun theGrid_isSquare_andSmallEnoughToBeBigOnAScreen() {
        val matrix = qrMatrix(pickupQrText("K7M3QX"))

        assertEquals(matrix.width, matrix.height)
        assertTrue("a short text needs a small grid, not ${matrix.width}", matrix.width <= 29)
    }
}
