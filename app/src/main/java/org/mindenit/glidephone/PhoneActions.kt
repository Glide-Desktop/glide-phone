package org.mindenit.glidephone

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import org.json.JSONObject
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Glide only: actions the computer can run on the phone, the counterpart of the phone running
 * the computer's commands. Offered with KDE Connect's run command packets the other way round
 * (`kdeconnect.runcommand` with the list, `kdeconnect.runcommand.request` with a key).
 */
internal object PhoneActions {
    private class Action(val key: String, val name: String, val run: (Context) -> Boolean)

    private fun global(action: Int): (Context) -> Boolean = {
        GlideAccessibilityService.instance?.performGlobalAction(action) == true
    }

    /** Whether the torch of camera [id] is lit now, whoever switched it on. */
    private fun torchLit(cameras: CameraManager, id: String): Boolean {
        val lit = ArrayBlockingQueue<Boolean>(1)
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == id) lit.offer(enabled)
            }
        }
        val thread = HandlerThread("GlideTorch").apply { start() }
        cameras.registerTorchCallback(callback, Handler(thread.looper))
        return try {
            lit.poll(500, TimeUnit.MILLISECONDS) == true
        } finally {
            cameras.unregisterTorchCallback(callback)
            thread.quitSafely()
        }
    }

    private fun toggleTorch(context: Context): Boolean = runCatching {
        val cameras = context.getSystemService(CameraManager::class.java) ?: return false
        val id = cameras.cameraIdList.firstOrNull {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false
        cameras.setTorchMode(id, !torchLit(cameras, id))
        true
    }.getOrDefault(false)

    private fun ringer(context: Context, mode: Int): Boolean = runCatching {
        context.getSystemService(AudioManager::class.java)?.ringerMode = mode
        true
    }.getOrDefault(false)

    private val ACTIONS = buildList {
        if (Build.VERSION.SDK_INT >= 28) {
            add(Action("lock", "Заблокувати телефон", global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)))
            add(Action("screenshot", "Знімок екрана телефону", global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)))
        }
        add(Action("notifications", "Відкрити сповіщення", global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)))
        add(Action("torch", "Ліхтарик", ::toggleTorch))
        add(Action("vibrate", "Режим вібрації", { ringer(it, AudioManager.RINGER_MODE_VIBRATE) }))
        add(Action("sound", "Увімкнути звук дзвінка", { ringer(it, AudioManager.RINGER_MODE_NORMAL) }))
    }

    /** Keys of the actions this phone offers, in the order the computer lists them. */
    val keys: List<String> get() = ACTIONS.map { it.key }

    /** Runs an action from the phone itself (to try it out). */
    fun run(context: Context, key: String): Boolean =
        ACTIONS.firstOrNull { it.key == key }?.run?.invoke(context.applicationContext) == true

    /** `kdeconnect.runcommand` with the actions, `commandList` a JSON string as KDE Connect sends it. */
    fun listPacket(): String {
        val list = JSONObject()
        ACTIONS.forEach { list.put(it.key, JSONObject().put("name", it.name).put("command", it.key)) }
        return JSONObject()
            .put("id", System.currentTimeMillis())
            .put("type", ProtocolPackets.TYPE_RUNCOMMAND)
            .put("body", JSONObject().put("commandList", list.toString()).put("canAddCommand", false))
            .toString() + "\n"
    }

    /** The computer's `kdeconnect.runcommand.request`; returns a packet to send back, if any. */
    fun handle(context: Context, body: JSONObject): String? {
        if (body.optBoolean("requestCommandList", false)) return listPacket()
        val key = body.optString("key").takeIf { it.isNotEmpty() } ?: return null
        val action = ACTIONS.firstOrNull { it.key == key } ?: return null
        android.util.Log.i("GlideLink", "the computer ran the phone action $key: ${action.run(context.applicationContext)}")
        return null
    }
}
