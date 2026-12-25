package io.github.paixent.gymtracker.feature.gym

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import android.view.animation.AnimationUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import io.github.paixent.gymtracker.core.gymengine.FigurePortrait
import io.github.paixent.gymtracker.core.gymengine.GymLayout
import io.github.paixent.gymtracker.core.gymengine.GymScene
import io.github.paixent.gymtracker.core.gymengine.Look
import io.github.paixent.gymtracker.core.gymengine.Music
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.SceneEvent
import io.github.paixent.gymtracker.core.gymengine.SceneMode
import io.github.paixent.gymtracker.core.gymengine.Training
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Hält die Szene mit allen fertigen Bildern, auch während ein anderer Bereich offen ist.
 * So steht das Gym beim Zurückkommen sofort da, und das Männchen macht weiter, wo es war.
 */
internal class SceneKeeper : AutoCloseable {
    private val background = ThreadPoolExecutor(
        1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue(), { Thread(it, "Gym-Bilder") }, ThreadPoolExecutor.DiscardPolicy(),
    )

    @Volatile
    var view: View? = null
    var onEvent: (SceneEvent) -> Unit = {}

    // Ereignisse kommen mitten aus dem Zeichnen und dürfen dort nichts am Bildschirm ändern.
    val scene = GymScene(BitmapImages, background, { view?.postInvalidate() }, { event -> view?.post { onEvent(event) } })

    private var gym: List<Any?>? = null
    private var training: Training? = null
    private var selected: Long? = null

    /** Gibt nur weiter, was sich geändert hat. Was man in der Szene selbst verschiebt, bleibt so stehen, bis die App etwas Neues weiß. */
    fun show(layout: GymLayout, style: RoomStyle, look: Look, accent: Int, training: Training?, music: Music?, mode: SceneMode, selected: Long?) {
        val gym = listOf(layout, style, look, accent)
        if (gym != this.gym) {
            this.gym = gym
            scene.setGym(layout, style, accent, look)
        }
        if (training != this.training) {
            this.training = training
            scene.setTraining(training)
        }
        scene.setMusic(music)
        scene.setMode(mode)
        if (selected != this.selected) {
            this.selected = selected
            scene.select(selected)
        }
        view?.invalidate()
    }

    override fun close() = background.shutdown()
}

/** Zeigt die Szene und meldet ihr die Finger. */
@SuppressLint("ViewConstructor")
private class GymSceneView(context: Context, private val keeper: SceneKeeper) : View(context) {
    private val scene = keeper.scene
    private val pen = CanvasPen()
    private var drawnAt = 0L
    private val nextFrame = Runnable(::drawSoon)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scene.isCalm = !ValueAnimator.areAnimatorsEnabled()
        keeper.view = this
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(nextFrame)
        scene.cancelFingers()
        if (keeper.view === this) keeper.view = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) =
        scene.resize(width, height, resources.displayMetrics.density.toDouble())

    override fun onDraw(canvas: Canvas) {
        val now = AnimationUtils.currentAnimationTimeMillis()
        drawnAt = now
        scene.advance(now / 1000.0)
        pen.canvas = canvas
        scene.paint(pen)
        val wait = scene.wait()
        removeCallbacks(nextFrame)
        when {
            wait == 0.0 -> postOnAnimation(nextFrame)
            wait < Double.POSITIVE_INFINITY -> postOnAnimationDelayed(nextFrame, (wait * 1000).toLong())
        }
    }

    /** Das Männchen allein braucht nur 60 Bilder pro Sekunde, das schont den Akku. Unter dem Finger zählt jedes Bild. */
    private fun drawSoon() {
        if (scene.isFollowingFinger || AnimationUtils.currentAnimationTimeMillis() - drawnAt >= 14) invalidate() else postOnAnimation(nextFrame)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val i = event.actionIndex
        val id = event.getPointerId(i)
        val time = event.eventTime / 1000.0
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                scene.fingerDown(id, event.getX(i), event.getY(i), time)
            }
            MotionEvent.ACTION_MOVE -> for (k in 0 until event.pointerCount) scene.fingerMoved(event.getPointerId(k), event.getX(k), event.getY(k), time)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> scene.fingerUp(id, time)
            MotionEvent.ACTION_CANCEL -> scene.cancelFingers()
        }
        invalidate()
        return true
    }
}

@Composable
internal fun GymCanvas(
    keeper: SceneKeeper, layout: GymLayout, style: RoomStyle, look: Look, accent: Int, training: Training?, music: Music?, mode: SceneMode, selectedId: Long?,
    modifier: Modifier, onEvent: (SceneEvent) -> Unit,
) {
    // Herangezoomt ragt der Raum weit über die Ränder.
    AndroidView({ GymSceneView(it, keeper) }, modifier.clipToBounds()) {
        keeper.onEvent = onEvent
        keeper.show(layout, style, look, accent, training, music, mode, selectedId)
        it.invalidate()
    }
}

private class FigurePortraitView(context: Context) : View(context) {
    private val pen = CanvasPen()
    private var portrait: FigurePortrait? = null

    var look: Look? = null
        set(value) {
            if (value == field || value == null) return
            field = value
            portrait = FigurePortrait(value)
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        pen.canvas = canvas
        portrait?.paint(pen, width, height, resources.displayMetrics.density.toDouble(), AnimationUtils.currentAnimationTimeMillis() / 1000.0)
        if (ValueAnimator.areAnimatorsEnabled()) postInvalidateOnAnimation()
    }
}

/** Das Männchen groß, bei Bizepscurls. */
@Composable
internal fun FigurePreview(look: Look, modifier: Modifier) = AndroidView(::FigurePortraitView, modifier) { it.look = look }

/** Ein stehendes Bild vom Männchen. */
internal suspend fun figureImage(look: Look, width: Int, height: Int): ImageBitmap = withContext(Dispatchers.Default) {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val pen = CanvasPen().apply { canvas = Canvas(bitmap) }
    FigurePortrait(look).paint(pen, width, height, height / 180.0, 0.0)
    bitmap.asImageBitmap()
}
