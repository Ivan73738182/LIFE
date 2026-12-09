package com.ivan.girlslife

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class Look(
    val shirt: FloatArray,
    val pants: FloatArray,
    val hair: FloatArray,
    val skin: FloatArray,
    val hairLong: Boolean
)

class Interactable(val name: String, val x: Float, val z: Float, val radius: Float, val action: () -> String)

class GameRenderer(
    private val onMessage: (String) -> Unit,
    private val onHint: (String) -> Unit
) : GLSurfaceView.Renderer {

    // Значения из UI-потока
    @Volatile var moveX = 0f
    @Volatile var moveY = 0f
    @Volatile var running = false
    @Volatile var camYaw = 0f
    @Volatile var interactRequested = false

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val mvp = FloatArray(16)

    private var program = 0
    private var uMvp = 0
    private var uLight = 0
    private var aPos = 0
    private var aCol = 0

    private var staticVbo = 0
    private var dynVbo = 0
    private var staticVerts = 0
    private val staticMesh = MeshBuilder()
    private val dynMesh = MeshBuilder()
    private val dynBuf: FloatBuffer =
        ByteBuffer.allocateDirect(1 shl 19).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private val solids = mutableListOf<FloatArray>()       // minX, maxX, minZ, maxZ
    private val interactables = mutableListOf<Interactable>()
    private val emilyPath = arrayOf(
        floatArrayOf(-8.5f, -5.5f),
        floatArrayOf(-3.5f, -7.5f),
        floatArrayOf(-9.5f, -3f)
    )
    private val emilyLines = listOf(
        "Эмили: Привет! Как прошёл день?",
        "Эмили: Может, вечером посмотрим фильм?",
        "Эмили: Я как раз собиралась заварить чай."
    )
    private var lineIdx = 0

    private val playerLook = Look(
        shirt = floatArrayOf(0.95f, 0.7f, 0.8f),
        pants = floatArrayOf(0.25f, 0.3f, 0.45f),
        hair = floatArrayOf(0.2f, 0.12f, 0.08f),
        skin = floatArrayOf(0.96f, 0.82f, 0.72f),
        hairLong = true
    )
    private val emilyLook = Look(
        shirt = floatArrayOf(0.95f, 0.94f, 0.88f),
        pants = floatArrayOf(0.3f, 0.45f, 0.75f),
        hair = floatArrayOf(0.38f, 0.22f, 0.12f),
        skin = floatArrayOf(0.96f, 0.82f, 0.72f),
        hairLong = true
    )

    // Состояние мира
    private var px = -5f
    private var pz = 6f
    private var pYaw = 0f
    private var walk = 0f
    private var walkAmp = 0f

    private var ex = -6f
    private var ez = -6f
    private var eYaw = 0f
    private var eWalk = 0f
    private var eAmp = 0f
    private var eTarget = 0
    private var eWait = 2f

    private var tvOn = false
    private var timeOfDay = 0.3f
    private var lastNs = 0L
    private var lastHint = ""

    init {
        buildWorld()
    }

    // ---------- Мир ----------

    private fun furn(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float,
                     r: Float, g: Float, b: Float) {
        staticMesh.box(x0, y0, z0, x1, y1, z1, r, g, b)
        solids.add(floatArrayOf(x0, x1, z0, z1))
    }

    private fun wallX(x: Float, z0: Float, z1: Float) {
        furn(x - 0.15f, 0f, z0, x + 0.15f, 3.2f, z1, 0.93f, 0.9f, 0.85f)
    }

    private fun wallZ(z: Float, x0: Float, x1: Float) {
        furn(x0, 0f, z - 0.15f, x1, 3.2f, z + 0.15f, 0.93f, 0.9f, 0.85f)
    }

    private fun tree(x: Float, z: Float) {
        furn(x - 0.25f, 0f, z - 0.25f, x + 0.25f, 2.4f, z + 0.25f, 0.4f, 0.26f, 0.14f)
        staticMesh.box(x - 1.6f, 2.2f, z - 1.6f, x + 1.6f, 4.2f, z + 1.6f, 0.18f, 0.5f, 0.22f)
    }

    private fun buildWorld() {
        // Земля
        staticMesh.box(-60f, -0.1f, -60f, 60f, 0f, 60f, 0.25f, 0.55f, 0.25f)

        // Полы: гостиная, кухня, столовая, холл
        staticMesh.box(-12f, -0.02f, -10f, 0f, 0.02f, 0f, 0.62f, 0.45f, 0.3f)
        staticMesh.box(0f, -0.02f, -10f, 12f, 0.02f, 0f, 0.85f, 0.85f, 0.82f)
        staticMesh.box(0f, -0.02f, 0f, 12f, 0.02f, 10f, 0.6f, 0.45f, 0.3f)
        staticMesh.box(-12f, -0.02f, 0f, 0f, 0.02f, 10f, 0.9f, 0.88f, 0.84f)

        // Внешние стены (вход с юга, проём x от -2 до 2)
        wallZ(-10f, -12f, 12f)
        wallZ(10f, -12f, -2f)
        wallZ(10f, 2f, 12f)
        wallX(-12f, -10f, 10f)
        wallX(12f, -10f, 10f)

        // Внутренние стены с проёмами
        wallZ(0f, -12f, -6f)
        wallZ(0f, -4f, 6f)
        wallZ(0f, 8f, 12f)
        wallX(0f, -10f, -5f)
        wallX(0f, -3f, 4f)
        wallX(0f, 6f, 10f)

        // Гостиная
        furn(-10f, 0f, -9.5f, -7f, 0.45f, -8f, 0.45f, 0.35f, 0.55f)     // диван
        furn(-7.3f, 0f, -9.5f, -6.9f, 0.9f, -8f, 0.45f, 0.35f, 0.55f)  // спинка
        furn(-11.8f, 1f, -9f, -11.6f, 2f, -6.5f, 0.1f, 0.1f, 0.12f)     // телевизор
        furn(-9.5f, 0f, -7.5f, -8.2f, 0.4f, -6.5f, 0.5f, 0.35f, 0.2f)   // журнальный столик
        furn(-3f, 0f, -9.7f, -1f, 1f, -9.3f, 0.6f, 0.3f, 0.25f)         // камин
        staticMesh.box(-10f, 0.02f, -7f, -6f, 0.04f, -3f, 0.7f, 0.25f, 0.3f) // ковёр

        // Кухня
        furn(1f, 0f, -9.5f, 9f, 0.9f, -8.5f, 0.85f, 0.85f, 0.85f)       // столешница
        furn(3f, 0f, -6f, 7f, 0.9f, -5f, 0.92f, 0.92f, 0.9f)             // кухонный остров
        furn(10.2f, 0f, -9.5f, 11.5f, 2f, -8.3f, 0.8f, 0.82f, 0.85f)     // холодильник

        // Столовая
        furn(3f, 0f, 6f, 8f, 0.75f, 7f, 0.45f, 0.3f, 0.2f)               // стол
        for (x in listOf(3.5f, 5.5f, 7.5f)) {
            furn(x - 0.25f, 0f, 4.9f, x + 0.25f, 0.45f, 5.3f, 0.35f, 0.25f, 0.2f)
            furn(x - 0.25f, 0f, 7.7f, x + 0.25f, 0.45f, 8.1f, 0.35f, 0.25f, 0.2f)
        }

        // Холл
        furn(-11.7f, 0f, 2f, -10.9f, 0.9f, 4f, 0.4f, 0.28f, 0.18f)      // консоль
        furn(-4f, 0f, 8.5f, -3.4f, 1.4f, 9.1f, 0.2f, 0.5f, 0.2f)        // растение

        // Территория
        furn(14f, 0f, -4f, 18f, 0.05f, 4f, 0.2f, 0.55f, 0.85f)          // бассейн
        tree(-18f, -14f)
        tree(18f, -14f)
        tree(20f, 8f)
        tree(-20f, 10f)

        // Интерактивные объекты
        interactables.add(Interactable("Диван", -8.5f, -8.7f, 1.6f) { "Ты села на диван. Уютно!" })
        interactables.add(Interactable("Телевизор", -10.5f, -7.5f, 1.8f) {
            tvOn = !tvOn
            if (tvOn) "Телевизор включён" else "Телевизор выключен"
        })
        interactables.add(Interactable("Камин", -2f, -8.5f, 1.8f) { "Камин тёплый и потрескивает." })
        interactables.add(Interactable("Плита", 5f, -8.5f, 2f) { "Ты поставила чайник." })
        interactables.add(Interactable("Холодильник", 10.8f, -8.8f, 1.6f) {
            "В холодильнике: молоко, яйца, сок."
        })
        interactables.add(Interactable("Стол", 5.5f, 6.5f, 2f) { "Можно поужинать вместе." })
        interactables.add(Interactable("Бассейн", 16f, 0f, 3f) { "Вода тёплая. Плавание добавим позже!" })
    }

    private fun collide(x: Float, z: Float, r: Float): FloatArray {
        var cx = x
        var cz = z
        for (s in solids) {
            val x0 = s[0] - r
            val x1 = s[1] + r
            val z0 = s[2] - r
            val z1 = s[3] + r
            if (cx > x0 && cx < x1 && cz > z0 && cz < z1) {
                val dl = cx - x0
                val dr = x1 - cx
                val dd = cz - z0
                val du = z1 - cz
                val m = min(min(dl, dr), min(dd, du))
                when (m) {
                    dl -> cx = x0
                    dr -> cx = x1
                    dd -> cz = z0
                    else -> cz = z1
                }
            }
        }
        return floatArrayOf(cx, cz)
    }

    // ---------- Логика ----------

    private fun interact(): String {
        if (hypot(ex - px, ez - pz) < 2.2f) {
            val line = emilyLines[lineIdx % emilyLines.size]
            lineIdx++
            return line
        }
        val item = interactables
            .filter { hypot(it.x - px, it.z - pz) < it.radius }
            .minByOrNull { hypot(it.x - px, it.z - pz) }
        return item?.action?.invoke() ?: "Здесь ничего нет."
    }

    private fun update(dt: Float) {
        timeOfDay = (timeOfDay + dt / DAY_SECONDS) % 1f

        // Игрок: движение относительно камеры
        val mag = min(hypot(moveX, moveY), 1f)
        val moving = mag > 0.08f
        if (moving) {
            val speed = (if (running) 5f else 2.3f) * mag
            val sy = sin(camYaw)
            val cy = cos(camYaw)
            val dx = cy * moveX - sy * moveY
            val dz = -sy * moveX - cy * moveY
            val len = max(hypot(dx, dz), 1e-4f)
            val c = collide(px + dx / len * speed * dt, pz + dz / len * speed * dt, 0.3f)
            px = c[0]
            pz = c[1]
            pYaw = atan2(dx, dz)
            walk += dt * (if (running) 11f else 7f)
        }
        walkAmp += ((if (moving) 1f else 0f) - walkAmp) * min(1f, dt * 8f)

        // Эмили: патруль по гостиной
        val target = emilyPath[eTarget]
        val edx = target[0] - ex
        val edz = target[1] - ez
        val dist = hypot(edx, edz)
        var eMoving = false
        if (eWait > 0f) {
            eWait -= dt
        } else if (dist < 0.15f) {
            eTarget = (eTarget + 1) % emilyPath.size
            eWait = 2f + Random.nextFloat() * 3f
        } else {
            eMoving = true
            val sp = 1.1f * dt
            val c = collide(ex + edx / dist * sp, ez + edz / dist * sp, 0.3f)
            ex = c[0]
            ez = c[1]
            eYaw = atan2(edx, edz)
            eWalk += dt * 6f
        }
        eAmp += ((if (eMoving) 1f else 0f) - eAmp) * min(1f, dt * 8f)

        if (interactRequested) {
            interactRequested = false
            onMessage(interact())
        }

        val nearEmily = hypot(ex - px, ez - pz) < 2.2f
        val nearItem = interactables.firstOrNull { hypot(it.x - px, it.z - pz) < it.radius }
        val hint = if (nearEmily) "Эмили" else (nearItem?.name ?: "")
        if (hint != lastHint) {
            lastHint = hint
            onHint(hint)
        }
    }

    // ---------- Отрисовка ----------

    private fun drawHuman(x: Float, z: Float, yaw: Float, phase: Float, amp: Float, look: Look) {
        val sw = sin(phase) * 0.35f * amp
        val p = look.pants
        val sh = look.shirt
        val sk = look.skin
        val hr = look.hair
        // ноги
        dynMesh.boxRot(x, z, yaw, -0.1f, 0.425f, sw * 0.5f, 0.14f, 0.85f, 0.14f, p[0], p[1], p[2])
        dynMesh.boxRot(x, z, yaw, 0.1f, 0.425f, -sw * 0.5f, 0.14f, 0.85f, 0.14f, p[0], p[1], p[2])
        // торс
        dynMesh.boxRot(x, z, yaw, 0f, 1.15f, 0f, 0.36f, 0.6f, 0.2f, sh[0], sh[1], sh[2])
        // руки
        dynMesh.boxRot(x, z, yaw, -0.25f, 1.12f, -sw * 0.5f, 0.1f, 0.6f, 0.1f, sh[0], sh[1], sh[2])
        dynMesh.boxRot(x, z, yaw, 0.25f, 1.12f, sw * 0.5f, 0.1f, 0.6f, 0.1f, sh[0], sh[1], sh[2])
        // голова
        dynMesh.boxRot(x, z, yaw, 0f, 1.6f, 0f, 0.19f, 0.22f, 0.2f, sk[0], sk[1], sk[2])
        // волосы
        dynMesh.boxRot(x, z, yaw, 0f, 1.73f, 0f, 0.21f, 0.09f, 0.22f, hr[0], hr[1], hr[2])
        val backLen = if (look.hairLong) 0.5f else 0.2f
        dynMesh.boxRot(x, z, yaw, 0f, 1.69f - backLen / 2f, -0.1f, 0.21f, backLen, 0.06f,
            hr[0], hr[1], hr[2])
    }

    private fun buildDynamic() {
        dynMesh.clear()
        val tv = if (tvOn) floatArrayOf(0.55f, 0.8f, 1f) else floatArrayOf(0.07f, 0.07f, 0.09f)
        dynMesh.box(-11.6f, 1.1f, -8.9f, -11.55f, 1.9f, -6.6f, tv[0], tv[1], tv[2])
        drawHuman(ex, ez, eYaw, eWalk, eAmp, emilyLook)
        drawHuman(px, pz, pYaw, walk, walkAmp, playerLook)
    }

    private fun drawVbo(vbo: Int, count: Int) {
        if (count == 0) return
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 24, 0)
        GLES20.glEnableVertexAttribArray(aCol)
        GLES20.glVertexAttribPointer(aCol, 3, GLES20.GL_FLOAT, false, 24, 12)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
    }

    private fun compile(type: Int, src: String): Int {
        val sh = GLES20.glCreateShader(type)
        GLES20.glShaderSource(sh, src)
        GLES20.glCompileShader(sh)
        return sh
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, VERT))
        GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, FRAG))
        GLES20.glLinkProgram(program)
        uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        uLight = GLES20.glGetUniformLocation(program, "uLight")
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        aCol = GLES20.glGetAttribLocation(program, "aCol")

        val fb = ByteBuffer.allocateDirect(staticMesh.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(staticMesh.data, 0, staticMesh.size)
        fb.position(0)

        val ids = IntArray(2)
        GLES20.glGenBuffers(2, ids, 0)
        staticVbo = ids[0]
        dynVbo = ids[1]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, staticVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, staticMesh.size * 4, fb, GLES20.GL_STATIC_DRAW)
        staticVerts = staticMesh.vertices
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        Matrix.perspectiveM(proj, 0, 55f, width.toFloat() / max(height, 1), 0.1f, 200f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0f else min((now - lastNs) / 1e9f, 0.05f)
        lastNs = now
        update(dt)

        // День и ночь
        val sunH = sin(2f * PI.toFloat() * (timeOfDay - 0.25f))
        val day = (sunH * 2.5f + 0.5f).coerceIn(0f, 1f)
        val light = 0.3f + 0.7f * day
        GLES20.glClearColor(
            lerp(0.04f, 0.5f, day),
            lerp(0.06f, 0.75f, day),
            lerp(0.14f, 0.98f, day),
            1f
        )
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // Камера за спиной героини
        val camX = px + sin(camYaw) * CAM_DIST
        val camZ = pz + cos(camYaw) * CAM_DIST
        Matrix.setLookAtM(view, 0, camX, 2.6f, camZ, px, 1.2f, pz, 0f, 1f, 0f)
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)

        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
        GLES20.glUniform1f(uLight, light)

        drawVbo(staticVbo, staticVerts)

        buildDynamic()
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, dynVbo)
        dynBuf.clear()
        dynBuf.put(dynMesh.data, 0, dynMesh.size)
        dynBuf.position(0)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, dynMesh.size * 4, dynBuf, GLES20.GL_DYNAMIC_DRAW)
        drawVbo(dynVbo, dynMesh.vertices)
    }

    companion object {
        const val DAY_SECONDS = 1800f   // один игровой день = 30 минут
        const val CAM_DIST = 4.5f

        private const val VERT = """
            attribute vec3 aPos;
            attribute vec3 aCol;
            uniform mat4 uMvp;
            varying vec3 vCol;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
                vCol = aCol;
            }
        """

        private const val FRAG = """
            precision mediump float;
            varying vec3 vCol;
            uniform float uLight;
            void main() {
                gl_FragColor = vec4(vCol * uLight, 1.0);
            }
        """
    }
}
