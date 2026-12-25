package com.equilytics.smartapi;

import com.equilytics.smartapi.auth.SmartApiAuthClient;
import com.equilytics.smartapi.auth.SmartApiCredentials;
import com.equilytics.smartapi.auth.SmartApiSession;
import com.equilytics.smartapi.auth.TotpGenerator;
import com.equilytics.smartapi.http.SmartApiConfig;
import com.equilytics.smartapi.http.SmartApiHttpClient;

import java.time.Clock;

// Temporary runner: proves that login works. Delete it once the real flow exists.
public class SmartApiLoginApp {

    public static void main(String[] args) {
        Clock clock = Clock.systemUTC();
        SmartApiCredentials credentials = SmartApiCredentials.fromEnvironment();
        SmartApiConfig config = SmartApiConfig.fromEnvironment();
        TotpGenerator totp = new TotpGenerator(clock);

        // This code changes every 30 seconds. Compare it with your authenticator app.
        System.out.println("Current TOTP: " + totp.generate(credentials.totpSecret()));

        SmartApiHttpClient http = new SmartApiHttpClient(config, credentials.apiKey());
        SmartApiAuthClient auth = new SmartApiAuthClient(http, credentials, totp, clock);

        SmartApiSession session = auth.login();

        System.out.println("Login OK: " + session);
        // lengths only: a token must never be printed
        System.out.println("jwtToken length: " + session.jwtToken().length());
        System.out.println("refreshToken present: " + (session.refreshToken() != null));
        System.out.println("feedToken present: " + (session.feedToken() != null));
    }
}