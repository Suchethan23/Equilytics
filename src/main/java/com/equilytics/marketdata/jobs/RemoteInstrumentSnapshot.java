package com.equilytics.marketdata.jobs;

import java.io.*;
import java.net.URI;
import java.time.Duration;
import javax.net.ssl.HttpsURLConnection;

/** Fixed provider origin/path; no credentials, redirects or user-controlled URL. */
final class RemoteInstrumentSnapshot {
    static final URI SOURCE=URI.create("https://margincalculator.angelone.in/OpenAPI_File/files/OpenAPIScripMaster.json");
    static final int MAX_BYTES=64*1024*1024;
    static byte[] download() throws IOException {
        var connection=(HttpsURLConnection)SOURCE.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(10_000);
        connection.setRequestProperty("Accept","application/json");
        connection.setRequestProperty("Accept-Encoding","gzip, identity");
        long start=System.nanoTime();
        try {
            if(connection.getResponseCode()!=200) throw new IOException("Snapshot HTTP failure");
            long length=connection.getContentLengthLong();
            if(length>MAX_BYTES) throw new IOException("Snapshot too large");
            String encoding=connection.getContentEncoding();
            if(encoding!=null && !"identity".equalsIgnoreCase(encoding) && !"gzip".equalsIgnoreCase(encoding)) throw new IOException("Unexpected content encoding");
            byte[] wire;
            try(var input=connection.getInputStream()) { wire=readBounded(input,length,MAX_BYTES,start); }
            if("gzip".equalsIgnoreCase(encoding)) {
                try(var decoded=new java.util.zip.GZIPInputStream(new ByteArrayInputStream(wire))) {
                    return readBounded(decoded,-1,MAX_BYTES,start);
                }
            }
            return wire;
        } finally { connection.disconnect(); }
    }
    static byte[] readBounded(InputStream input,long length,int max,long start) throws IOException {
        var output=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];
        int n;
        while((n=input.read(buffer))!=-1) {
            if(System.nanoTime()-start>Duration.ofSeconds(90).toNanos() || n>max-output.size()) throw new IOException("Snapshot limit exceeded");
            output.write(buffer,0,n);
        }
        if(length>=0 && length!=output.size()) throw new IOException("Incomplete snapshot");
        return output.toByteArray();
    }
}
