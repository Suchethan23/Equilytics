package com.equilytics.strategy;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

/** One explicitly configured local admin/private chat. No user-supplied destination or URL. */
@Component
final class TelegramRoute {
    private final boolean enabled;
    private final long adminId;
    private final String token,chat,fingerprint;
    TelegramRoute(@Value("${equilytics.strategy.telegram-enabled:false}") boolean enabled,
                  @Value("${equilytics.strategy.monitor-enabled:false}") boolean monitor,
                  @Value("${equilytics.strategy.telegram-admin-id:0}") long adminId,
                  @Value("${equilytics.strategy.telegram-token:}") String token,
                  @Value("${equilytics.strategy.telegram-chat:}") String chat){
        this.enabled=enabled;this.adminId=adminId;this.token=enabled?token:"";this.chat=enabled?chat:"";
        if(enabled&&(!monitor||adminId<=0||!token.matches("[0-9]{5,20}:[A-Za-z0-9_-]{20,100}")||!chat.matches("[1-9][0-9]{0,18}")))
            throw new IllegalStateException("Telegram requires enabled monitoring, an admin ID, bot token and positive private chat ID");
        try{fingerprint=enabled?HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
            .digest((adminId+":"+chat+":"+token).getBytes(StandardCharsets.UTF_8))):null;}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable");}
    }
    boolean enabled(){return enabled;}
    long adminId(){return adminId;}
    String fingerprint(){return fingerprint;}
    String send(String message){
        if(!enabled)return "EXPIRED";
        try{
            var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
            String body="chat_id="+chat+"&text="+URLEncoder.encode(message,StandardCharsets.UTF_8);
            var request=HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot"+token+"/sendMessage"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type","application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            int status=client.send(request,HttpResponse.BodyHandlers.discarding()).statusCode();
            // HTTP acceptance is not proof of user receipt. Never retry an ambiguous send.
            return status==200?"SENT":status>=400&&status<500?"FAILED":"UNKNOWN";
        }catch(InterruptedException e){Thread.currentThread().interrupt();return "UNKNOWN";}
        catch(java.io.IOException|RuntimeException e){return "UNKNOWN";}
    }
}
