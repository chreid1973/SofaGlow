package ca.threeholepunchmedia.sofaglow

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.view.WindowManager
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.net.Inet4Address
import java.net.NetworkInterface

class MobileSetupActivity:Activity() {
    private var server:MobileSetupServer?=null
    private val handler=Handler(Looper.getMainLooper())
    private var pending:AlertDialog?=null
    private val expiry=Runnable { finish() }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER; setPadding(24,16,24,16); setBackgroundColor(Color.rgb(12,17,27)) }
        fun label(s:String,size:Float)=TextView(this).apply { text=s; textSize=size; setTextColor(Color.WHITE); gravity=Gravity.CENTER }
        root.addView(label("Configure SofaGlow from your phone",26f))
        val close=Button(this).apply { text="End session"; setOnClickListener{finish()} }
        try {
            val address=NetworkInterface.getNetworkInterfaces().toList().filter{it.isUp && !it.isLoopback && !it.name.startsWith("tun")}.flatMap{it.inetAddresses.toList()}.filterIsInstance<Inet4Address>().firstOrNull{it.isSiteLocalAddress} ?: error("No local IPv4 address")
            val active=MobileSetupServer(this,address) { changes, completed ->
                runOnUiThread {
                    if(isFinishing || server?.isActive!=true || pending!=null) completed(false)
                    else {
                        val dialog=AlertDialog.Builder(this).setTitle("Apply phone settings?")
                            .setMessage("The paired phone submitted "+changes.length()+" setting changes. Approve only if you initiated this request.")
                            .setPositiveButton("Apply"){_,_-> completed(true)}
                            .setNegativeButton("Reject"){_,_-> completed(false)}
                            .create()
                        pending=dialog
                        dialog.setOnCancelListener{completed(false)}
                        dialog.setOnDismissListener{pending=null}
                        dialog.show()
                    }
                }
            }
            server=active
            active.start()
            val url=active.url
            val matrix=QRCodeWriter().encode(url,BarcodeFormat.QR_CODE,320,320)
            val pixels=IntArray(320*320){i->if(matrix[i%320,i/320])Color.BLACK else Color.WHITE}
            val bitmap=Bitmap.createBitmap(pixels,320,320,Bitmap.Config.ARGB_8888)
            val qr=ImageView(this).apply { setImageBitmap(bitmap); contentDescription="Pairing QR code"; scaleType=ImageView.ScaleType.FIT_CENTER }
            root.addView(qr,LinearLayout.LayoutParams(-1,0,1f))
            root.addView(label(url,13f))
            root.addView(label("Same Wi-Fi or LAN only • Expires in 10 minutes • Confirm changes on TV",15f))
            root.addView(label("Local HTTP is not encrypted. Use a trusted private network.",13f))
            handler.postDelayed(expiry,600000)
        } catch(e:Exception) {
            server?.close(); server=null
            root.addView(label("Unable to start pairing. Connect to your local network and try again.",18f))
        }
        root.addView(close)
        setContentView(root)
        close.requestFocus()
    }
    override fun onStop(){ super.onStop(); server?.close(); server=null; handler.removeCallbacks(expiry); pending?.dismiss(); if(!isFinishing)finish() }
    override fun onDestroy(){ server?.close(); handler.removeCallbacks(expiry); super.onDestroy() }
}
