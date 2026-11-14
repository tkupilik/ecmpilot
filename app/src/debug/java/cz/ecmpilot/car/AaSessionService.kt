package cz.ecmpilot.car

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.content.ContextCompat
import cz.ecmpilot.PilotApplication
import cz.ecmpilot.R

/** Keep the active projection session alive under another AA app or a locked phone. */
class AaSessionService : Service() {
    override fun onCreate() {
        super.onCreate()
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("android-auto","Android Auto connection",NotificationManager.IMPORTANCE_LOW))
        val notification=Notification.Builder(this,"android-auto")
            .setContentTitle("eCMPilot").setContentText("Android Auto vehicle data connected")
            .setSmallIcon(R.drawable.ic_stat_gateway).setOngoing(true).build()
        startForeground(201,notification)
        (application as PilotApplication).repository.setConsumer("aa-service",true)
    }
    override fun onStartCommand(intent: Intent?,flags: Int,startId: Int)=START_NOT_STICKY
    override fun onBind(intent: Intent?): IBinder?=null
    override fun onDestroy() {
        (application as PilotApplication).repository.setConsumer("aa-service",false)
        super.onDestroy()
    }
    companion object {
        fun connected(context: Context,active: Boolean) {
            val intent=Intent(context,AaSessionService::class.java)
            if (active) runCatching { ContextCompat.startForegroundService(context,intent) }
                .onFailure { android.util.Log.w("eCMPilot", "Android Auto background connection could not start", it) }
            else context.stopService(intent)
        }
    }
}
