package bitacora.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.hardware.Camera
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object Codigos {
    /** Un punto por píxel: se agranda al dibujar, sin suavizar. */
    fun imagen(texto: String): Bitmap {
        val m = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 3))
        return Bitmap.createBitmap(IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) Color.BLACK else Color.WHITE }, m.width, m.height, Bitmap.Config.ARGB_8888)
    }
    /** Prueba dos formas de separar negro de blanco: a algunas imágenes las entiende solo una. */
    fun leer(l: LuminanceSource): String? {
        for (b in listOf(HybridBinarizer(l), GlobalHistogramBinarizer(l))) try { return QRCodeReader().decode(BinaryBitmap(b), mapOf(DecodeHintType.TRY_HARDER to true)).text } catch (e: ReaderException) { }
        return null
    }

    /** Muestra un código, o varios uno tras otro. Siempre negro sobre blanco, también de noche. */
    fun vista(a: MainActivity, textos: List<String>): View = object : View(a) {
        private val imagenes = textos.map { imagen(it) }; private var i = 0; private val p = Paint(); private val r = Rect()
        private val h = Handler(Looper.getMainLooper()); private val pasar = object : Runnable { override fun run() { i = (i + 1) % imagenes.size; invalidate(); h.postDelayed(this, 280) } }
        init { contentDescription = "Código para escanear"; tag = bitacora.ui.Kit.GRANDE; if (imagenes.size > 1) h.postDelayed(pasar, 280) }
        override fun onDetachedFromWindow() { h.removeCallbacks(pasar); super.onDetachedFromWindow() }
        override fun onDraw(c: Canvas) {
            val b = imagenes[i]; val e = maxOf(1, minOf(width, height) / b.width); val l = b.width * e
            r.set((width - l) / 2, (height - l) / 2, (width + l) / 2, (height + l) / 2); p.isFilterBitmap = false; c.drawBitmap(b, null, r, p)
        }
    }
}

/**
 * La cámara buscando un código QR. Usa la interfaz vieja de Android a propósito: funciona desde el
 * primer teléfono que admite la app y no pide bibliotecas. No guarda ninguna imagen.
 * [seguido]: sigue leyendo después del primero. [alLeer] se llama en el hilo de la pantalla.
 */
@Suppress("DEPRECATION")
@SuppressLint("ViewConstructor")
class Escaner(c: Context, private val seguido: Boolean = false, private val alLeer: (String) -> Unit) : FrameLayout(c), SurfaceHolder.Callback {
    private var camara: Camera? = null
    private val hilo = HandlerThread("escaner").apply { start() }; private val h = Handler(hilo.looper); private val ui = Handler(Looper.getMainLooper())
    private val sup = SurfaceView(c)
    @Volatile private var viva = true
    private var ultimo = ""

    init { clipChildren = true; contentDescription = "Cámara para leer el código"; tag = bitacora.ui.Kit.GRANDE; addView(sup); sup.holder.addCallback(this) }

    /** La imagen de la cámara llena el cuadro sin deformarse: lo que sobra queda afuera. */
    private var proporcion = 4f / 3
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l; val hh = b - t; var x = w; var y = (w * proporcion).toInt(); if (y < hh) { y = hh; x = (hh / proporcion).toInt() }
        sup.layout((w - x) / 2, (hh - y) / 2, (w + x) / 2, (hh + y) / 2)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        try {
            val id = (0 until Camera.getNumberOfCameras()).firstOrNull { Camera.CameraInfo().also { i -> Camera.getCameraInfo(it, i) }.facing == Camera.CameraInfo.CAMERA_FACING_BACK } ?: 0
            val info = Camera.CameraInfo().also { Camera.getCameraInfo(id, it) }; val cam = Camera.open(id); camara = cam
            cam.parameters = cam.parameters.apply {
                supportedPreviewSizes.filter { it.width in 640..1920 }.minByOrNull { Math.abs(it.width * it.height - 1280 * 960) }?.let { setPreviewSize(it.width, it.height) }
                if (Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE in supportedFocusModes) focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            }
            cam.setDisplayOrientation(info.orientation % 360); cam.setPreviewDisplay(holder); val s = cam.parameters.previewSize
            proporcion = s.width / s.height.toFloat(); requestLayout()
            cam.setPreviewCallbackWithBuffer { d, _ -> if (viva) h.post { mirar(d, s.width, s.height); if (viva) try { cam.addCallbackBuffer(d) } catch (e: RuntimeException) { } } }
            repeat(2) { cam.addCallbackBuffer(ByteArray(s.width * s.height * 3 / 2)) }; cam.startPreview()
        } catch (e: RuntimeException) { soltarCamara() } catch (e: java.io.IOException) { soltarCamara() }
    }
    private fun mirar(d: ByteArray, w: Int, hh: Int) {
        val t = Codigos.leer(PlanarYUVLuminanceSource(d, w, hh, 0, 0, w, hh, false)) ?: return
        if (t == ultimo) return
        ultimo = t; if (!seguido) viva = false
        ui.post { alLeer(t) }
    }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
    override fun surfaceDestroyed(holder: SurfaceHolder) = soltarCamara()
    private fun soltarCamara() { camara?.let { try { it.setPreviewCallbackWithBuffer(null); it.stopPreview(); it.release() } catch (e: RuntimeException) { } }; camara = null }
    fun soltar() { viva = false; soltarCamara(); hilo.quitSafely() }
}
