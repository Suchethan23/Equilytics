package com.equilytics.smartapi.live;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

/** SmartAPI 2.0 NSE cash LTP frame (51 bytes, little endian, prices in paise). */
public record LtpPacket(String token,long sequence,Instant timestamp,BigDecimal price) {
    public static LtpPacket decode(byte[] data) {
        if(data.length!=51 || data[0]!=1 || data[1]!=1) throw new IllegalArgumentException("Invalid LTP frame");
        int end=2;while(end<27 && data[end]!=0)end++;
        String token=new String(data,2,end-2,StandardCharsets.US_ASCII);
        if(!token.matches("[0-9]{1,25}"))throw new IllegalArgumentException("Invalid token");
        var b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        long seq=b.getLong(27),time=b.getLong(35),price=b.getLong(43);
        if(seq<0 || time<=0 || price<=0)throw new IllegalArgumentException("Invalid LTP values");
        return new LtpPacket(token,seq,Instant.ofEpochMilli(time),BigDecimal.valueOf(price,2));
    }
}
