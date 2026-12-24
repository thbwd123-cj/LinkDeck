package cn.linkdeck.adb;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class UpdateProvider extends ContentProvider{
  static final String AUTH="cn.linkdeck.adb.selfupdate",MIME="application/vnd.android.package-archive";
  public boolean onCreate(){return true;}
  private File file(Uri uri){
    String n=uri.getLastPathSegment();
    if(!AUTH.equals(uri.getAuthority())||uri.getPathSegments().size()!=1||!PhoneUpdates.valid(n))throw new SecurityException();
    return new File(getContext().getCacheDir(),"phone-updates/"+n);
  }
  public String getType(Uri uri){file(uri);return MIME;}
  public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
    if(!"r".equals(mode))throw new FileNotFoundException();
    return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);
  }
  public Cursor query(Uri u,String[] cols,String where,String[] args,String sort){
    File f=file(u);
    if(cols==null)cols=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
    MatrixCursor result=new MatrixCursor(cols);
    if(f.isFile()){
      MatrixCursor.RowBuilder row=result.newRow();
      for(String col:cols){
        if(OpenableColumns.DISPLAY_NAME.equals(col))row.add("LinkDeck.apk");
        else if(OpenableColumns.SIZE.equals(col))row.add(f.length());
        else row.add(null);
      }
    }
    return result;
  }
  public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
  public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
  public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
