package com.cxt.api.auth;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * B-01 凭证哈希与随机 Token 工具。
 *
 * <p>Token 明文高熵，库中只存 SHA-256 十六进制哈希；appSecret 使用 PBKDF2 加盐哈希，
 * 校验使用常量时间比较。JDK8 若没有 PBKDF2WithHmacSHA256 则自动回退 SHA1，并在哈希串前缀中记录算法。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public final class BpmTokenCrypto {

    private static final String PREF_SHA256 = "pbkdf2sha256";
    private static final String PREF_SHA1 = "pbkdf2sha1";
    private static final String ALG_SHA256 = "PBKDF2WithHmacSHA256";
    private static final String ALG_SHA1 = "PBKDF2WithHmacSHA1";
    private static final int ITERATIONS = 100000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;
    private static final char[] HEX = "0123456789abcdef".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private BpmTokenCrypto() {
    }

    /** 生成 URL 安全的随机 Token（prefix + random）。 */
    public static String randomToken(String prefix, int byteLength) {
        byte[] bytes = new byte[byteLength];
        RANDOM.nextBytes(bytes);
        String body = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return (prefix == null ? "" : prefix) + body;
    }

    /** 生成 appKey（AK + 16 位大写十六进制）。 */
    public static String randomAppKey() {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder("AK");
        for (byte b : bytes) {
            sb.append(Character.toUpperCase(HEX[(b >> 4) & 0x0F]));
            sb.append(Character.toUpperCase(HEX[b & 0x0F]));
        }
        return sb.toString();
    }

    /** 生成一次性 appSecret（32 字节 URL 安全随机串）。 */
    public static String randomAppSecret() {
        return randomToken("", 32);
    }

    /** 计算 Token 明文 SHA-256 十六进制哈希。 */
    public static String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return toHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /** 取 Token 脱敏前缀（前 14 字符），用于管理端展示与排查。 */
    public static String tokenPrefix(String token) {
        if (token == null) {
            return "";
        }
        return token.length() <= 14 ? token : token.substring(0, 14);
    }

    /** 生成 appSecret 的 PBKDF2 哈希串。 */
    public static String hashAppSecret(String secret) {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        try {
            byte[] hash = pbkdf2(secret, salt, ITERATIONS, ALG_SHA256);
            return PREF_SHA256 + "$" + ITERATIONS + "$"
                    + Base64.getEncoder().withoutPadding().encodeToString(salt) + "$"
                    + Base64.getEncoder().withoutPadding().encodeToString(hash);
        } catch (GeneralSecurityException e) {
            try {
                byte[] hash = pbkdf2(secret, salt, ITERATIONS, ALG_SHA1);
                return PREF_SHA1 + "$" + ITERATIONS + "$"
                        + Base64.getEncoder().withoutPadding().encodeToString(salt) + "$"
                        + Base64.getEncoder().withoutPadding().encodeToString(hash);
            } catch (GeneralSecurityException ex) {
                throw new IllegalStateException("PBKDF2 not available", ex);
            }
        }
    }

    /** 校验 appSecret 与存储哈希是否匹配。 */
    public static boolean verifyAppSecret(String secret, String storedHash) {
        if (secret == null || storedHash == null) {
            return false;
        }
        String[] parts = storedHash.split("\\$");
        if (parts.length != 4) {
            return false;
        }
        String alg;
        if (PREF_SHA256.equals(parts[0])) {
            alg = ALG_SHA256;
        } else if (PREF_SHA1.equals(parts[0])) {
            alg = ALG_SHA1;
        } else {
            return false;
        }
        try {
            int iterations = Integer.parseInt(parts[1]);
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] expected = Base64.getDecoder().decode(parts[3]);
            byte[] actual = pbkdf2(secret, salt, iterations, alg);
            return MessageDigest.isEqual(expected, actual);
        } catch (RuntimeException e) {
            return false;
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    private static byte[] pbkdf2(String secret, byte[] salt, int iterations, String algorithm)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(secret.toCharArray(), salt, iterations, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance(algorithm).generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    private static String toHex(byte[] bytes) {
        char[] chars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            chars[i * 2] = HEX[v >>> 4];
            chars[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(chars);
    }
}