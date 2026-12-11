package com.wbpluto.glimstats;

import android.app.*;
import android.content.*;
import android.os.*;

/** Only lives during the user-initiated pairing flow; RemoteInput keeps Settings visible. */
public final class PairingService extends Service {
 static final String CHANNEL="wireless_pairing",REPLY="pair_code";
 private static final int NOTICE=71;
 private final Runnable observer=()->update();
 static void channel(Context c){((NotificationManager)c.getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(new NotificationChannel(CHANNEL,c.getString(R.string.wireless_title),NotificationManager.IMPORTANCE_HIGH));}
 @Override public void onCreate(){super.onCreate();channel(this);WirelessActivation.listen(observer);}
 @Override public int onStartCommand(Intent intent,int flags,int id){
  if(intent!=null&&"cancel".equals(intent.getAction())){WirelessActivation.cancel();stopSelf();return START_NOT_STICKY;}
  if(intent!=null&&"code".equals(intent.getAction())){
   Bundle reply=RemoteInput.getResultsFromIntent(intent);WirelessActivation.submit(reply==null?null:reply.getCharSequence(REPLY));
  }else WirelessActivation.begin(this,true);
  update();return START_NOT_STICKY;
 }
 private void update(){
  if(!WirelessActivation.busy()){stopForeground(true);stopSelf();return;}
  Context c=AppLanguage.wrap(this);int status=WirelessActivation.status();
  int mutable=Build.VERSION.SDK_INT>=31?0x02000000:0;
  PendingIntent reply=PendingIntent.getService(this,1,new Intent(this,PairingService.class).setAction("code"),PendingIntent.FLAG_UPDATE_CURRENT|mutable);
  PendingIntent cancel=PendingIntent.getService(this,2,new Intent(this,PairingService.class).setAction("cancel"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Action action=new Notification.Action.Builder(0,c.getString(R.string.wireless_enter_code),reply)
   .addRemoteInput(new RemoteInput.Builder(REPLY).setLabel(c.getString(R.string.wireless_code)).build()).setAllowGeneratedReplies(false).build();
  Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_stat)
   .setContentTitle(c.getString(R.string.wireless_title)).setContentText(c.getString(status==0?R.string.wireless_wait_code:status))
   .setStyle(new Notification.BigTextStyle().bigText(c.getString(status==0?R.string.wireless_wait_code:status)))
   .setOnlyAlertOnce(true).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE)
   .addAction(action).addAction(new Notification.Action.Builder(0,c.getString(R.string.cancel),cancel).build()).build();
  startForeground(NOTICE,n);
 }
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){WirelessActivation.remove(observer);super.onDestroy();}
}
