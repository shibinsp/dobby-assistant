package app.uprex.dobby;

import android.content.*;
import android.net.*;
import android.provider.OpenableColumns;
import android.database.Cursor;
import java.io.*;
import java.nio.file.Files;
import java.util.Locale;

final class Mac {
    static String name(Context c,Uri uri) {
        String name="";
        try(Cursor cursor=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(cursor!=null && cursor.moveToFirst()) name=cursor.getString(0);
        }
        return name;
    }
    static byte[] read(Context c,Uri uri,int limit) throws IOException {
        try(InputStream input=c.getContentResolver().openInputStream(uri)) {
            if(input==null) throw new IOException();
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            byte[] chunk=new byte[32768];
            int n;
            while((n=input.read(chunk))!=-1) {
                if(bytes.size()+n>limit) throw new IllegalStateException("Choose a smaller file.");
                bytes.write(chunk,0,n);
            }
            return bytes.toByteArray();
        }
    }
    static String file(Context c,Uri uri) throws Exception {
        String name=name(c,uri);
        String kind=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        if(!kind.matches("xlsx|pdf|docx|txt|md|csv")) return "Choose XLSX, DOCX, PDF, CSV, MD or TXT.";
        try(InputStream input=c.getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            byte[] chunk=new byte[32768];
            int n;
            while((n=input.read(chunk))!=-1) {
                if(bytes.size()+n>20971520) return "Choose a file under 20 MB.";
                bytes.write(chunk,0,n);
            }
            return name+"\n"+request(c,kind,bytes.toByteArray());
        }
    }
    static String request(Context c,String kind,byte[] data) throws Exception {
        File key=new File(c.getExternalFilesDir(null),"mac.key");
        try(LocalSocket s=new LocalSocket()) {
            s.connect(new LocalSocketAddress("uprex.dobby.review"));
            s.setSoTimeout(170000);
            DataOutputStream out=new DataOutputStream(s.getOutputStream());
            out.write(Files.readAllBytes(key.toPath()));
            out.writeBytes("\n"+kind+"\n");
            out.writeInt(data.length);
            out.write(data);
            out.flush();
            BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream(),"UTF-8"));
            StringBuilder result=new StringBuilder();
            String line;
            while((line=in.readLine())!=null) result.append(line).append("\n");
            if(result.length()==0) throw new IOException();
            return result.toString().trim();
        }
    }
}
