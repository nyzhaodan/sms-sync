package com.yd.smssync.common;

import android.util.Base64;

import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM 加密 + HMAC-SHA256 签名。
 * 密钥由配对密钥经 SHA-256 派生：前16字节做 AES-128，后16字节做 HMAC 密钥。
 */
public class Crypto {

    private static byte[] kdf(String secret) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(secret.getBytes("UTF-8"));
    }

    /** 返回 [ivBase64, ctBase64, sigBase64] */
    public static String[] encrypt(String secret, String plain) throws Exception {
        byte[] k = kdf(secret);
        SecretKeySpec aes = new SecretKeySpec(k, 0, 16, "AES");
        SecretKeySpec mac = new SecretKeySpec(k, 16, 16, "HmacSHA256");

        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);

        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, aes, new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(plain.getBytes("UTF-8"));

        Mac m = Mac.getInstance("HmacSHA256");
        m.init(mac);
        m.update(iv);
        m.update(ct);

        return new String[]{
                Base64.encodeToString(iv, Base64.NO_WRAP),
                Base64.encodeToString(ct, Base64.NO_WRAP),
                Base64.encodeToString(m.doFinal(), Base64.NO_WRAP)
        };
    }

    public static String decrypt(String secret, String ivB, String ctB, String sigB) throws Exception {
        byte[] k = kdf(secret);
        byte[] iv = Base64.decode(ivB, Base64.NO_WRAP);
        byte[] ct = Base64.decode(ctB, Base64.NO_WRAP);
        byte[] sig = Base64.decode(sigB, Base64.NO_WRAP);

        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(k, 16, 16, "HmacSHA256"));
        m.update(iv);
        m.update(ct);
        if (!MessageDigest.isEqual(m.doFinal(), sig)) {
            throw new SecurityException("签名校验失败");
        }

        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k, 0, 16, "AES"), new GCMParameterSpec(128, iv));
        return new String(c.doFinal(ct), "UTF-8");
    }

    public static String md5(String s) {
        try {
            MessageDigest d = MessageDigest.getInstance("MD5");
            byte[] b = d.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }
}