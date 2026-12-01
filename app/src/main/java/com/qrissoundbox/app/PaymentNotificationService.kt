package com.qrissoundbox.app
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.os.SystemClock
import java.security.MessageDigest
import java.util.LinkedHashMap
class PaymentNotificationService:NotificationListenerService(){
 companion object{private const val TAG="QRIS_SOUNDBOX";private const val WINDOW=10000L;private const val MAX=100}
 private val seen=LinkedHashMap<String,Long>()
 override fun onListenerConnected(){super.onListenerConnected();Log.i(TAG,"Listener connected")}
 override fun onNotificationPosted(sbn:StatusBarNotification){try{
  if(!MerchantConfig.allowedPackages.contains(sbn.packageName)){Log.d(TAG,"Package ditolak: ${sbn.packageName}");return}
  val n=sbn.notification
  if(n.flags and Notification.FLAG_ONGOING_EVENT!=0 || n.flags and Notification.FLAG_GROUP_SUMMARY!=0)return
  val e=n.extras;val title=e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty();val body=e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty();val big=e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty();val lines=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString(" "){it.toString()}.orEmpty()
  val msg=listOf(title,body,big,lines).filter{it.isNotBlank()}.distinct().joinToString(" ");Log.d(TAG,"RAW package=${sbn.packageName} title=$title message=$msg")
  if(!AmountExtractor.hasPaymentKeyword(msg))return;val amount=AmountExtractor.extract(msg)?:return;if(amount<=0||duplicate(sbn.packageName,title,msg,amount))return
  Log.i(TAG,"PAYMENT DETECTED package=${sbn.packageName} amount=$amount")
 }catch(ex:Exception){Log.e(TAG,"Notification processing error",ex)}}
 @Synchronized private fun duplicate(pkg:String,title:String,msg:String,amount:Long):Boolean{val now=SystemClock.elapsedRealtime();val iter=seen.entries.iterator();while(iter.hasNext())if(now-iter.next().value>WINDOW)iter.remove();val raw="$pkg|$title|$msg|$amount";val key=MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8)).joinToString(""){ b -> "%02x".format(b) };val old=seen[key];if(old!=null&&now-old<=WINDOW)return true;seen[key]=now;while(seen.size>MAX)seen.remove(seen.keys.first());return false}
}
