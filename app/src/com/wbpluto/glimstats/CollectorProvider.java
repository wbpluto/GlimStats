package com.wbpluto.glimstats;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

/** Only a shell/root caller may hand us a collector; ordinary apps cannot inject one. */
public final class CollectorProvider extends ContentProvider {
 @Override public boolean onCreate(){return true;}
 @Override public Bundle call(String method,String arg,Bundle extras){
  int uid=Binder.getCallingUid();
  if(uid!=2000&&uid!=0)throw new SecurityException("Shell activation required");
  if(AppRunState.exited(getContext()))return Bundle.EMPTY;
  if(!"attach-v1".equals(method)||extras==null)return Bundle.EMPTY;
  return AdbBridge.attach(extras.getBinder("collector"));
 }
 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){return null;}
 @Override public String getType(Uri uri){return null;}
 @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
 @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
 @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
}
