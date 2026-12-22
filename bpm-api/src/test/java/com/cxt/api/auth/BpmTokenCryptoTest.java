package com.cxt.api.auth;

import org.junit.Assert;
import org.junit.Test;

/**
 * B-01 凭证哈希与随机 Token 工具单测。
 *
 * @author WorkBuddy
 * @date 2026-12-21
 */
public class BpmTokenCryptoTest {

    @Test
    public void randomTokenShouldBeUrlSafeAndUnique() {
        String first = BpmTokenCrypto.randomToken("bpm_st_", 32);
        String second = BpmTokenCrypto.randomToken("bpm_st_", 32);

        Assert.assertTrue(first.startsWith("bpm_st_"));
        Assert.assertTrue(first.length() > 40);
        Assert.assertNotEquals(first, second);
        Assert.assertTrue(first.matches("^[A-Za-z0-9_-]+$"));
    }

    @Test
    public void randomAppKeyAndSecretShouldMatchFormat() {
        String key = BpmTokenCrypto.randomAppKey();
        String secret = BpmTokenCrypto.randomAppSecret();

        Assert.assertTrue(key.matches("^AK[0-9A-F]{16}$"));
        Assert.assertTrue(secret.length() >= 40);
        Assert.assertNotEquals(secret, BpmTokenCrypto.randomAppSecret());
    }

    @Test
    public void hashTokenShouldBeDeterministicSha256Hex() {
        String raw = "bpm_at_sample-token";
        String hash1 = BpmTokenCrypto.hashToken(raw);
        String hash2 = BpmTokenCrypto.hashToken(raw);

        Assert.assertEquals(hash1, hash2);
        Assert.assertEquals(64, hash1.length());
        Assert.assertTrue(hash1.matches("^[0-9a-f]{64}$"));
        Assert.assertNotEquals(hash1, BpmTokenCrypto.hashToken(raw + "x"));
    }

    @Test
    public void tokenPrefixShouldTruncateToFourteenChars() {
        Assert.assertEquals("short", BpmTokenCrypto.tokenPrefix("short"));
        Assert.assertEquals("0123456789abcd", BpmTokenCrypto.tokenPrefix("0123456789abcdefgh"));
        Assert.assertEquals("", BpmTokenCrypto.tokenPrefix(null));
    }

    @Test
    public void appSecretHashShouldVerifyCorrectSecretAndRejectWrongOrTampered() {
        String secret = "S3cret-For-Test";
        String hash = BpmTokenCrypto.hashAppSecret(secret);

        Assert.assertTrue(hash.startsWith("pbkdf2"));
        Assert.assertTrue(BpmTokenCrypto.verifyAppSecret(secret, hash));
        Assert.assertFalse(BpmTokenCrypto.verifyAppSecret("wrong", hash));
        Assert.assertFalse(BpmTokenCrypto.verifyAppSecret(secret, hash + "x"));
        Assert.assertFalse(BpmTokenCrypto.verifyAppSecret(secret, null));
        Assert.assertFalse(BpmTokenCrypto.verifyAppSecret(null, hash));
        Assert.assertFalse(BpmTokenCrypto.verifyAppSecret(secret, "malformed"));
        Assert.assertFalse(BpmTokenCrypto.verifyAppSecret(secret, "unknown$1000$c2FsdA$aGFzaA"));
    }

    @Test
    public void appSecretHashShouldUseRandomSaltSoSameSecretProducesDifferentHash() {
        String hash1 = BpmTokenCrypto.hashAppSecret("same-secret");
        String hash2 = BpmTokenCrypto.hashAppSecret("same-secret");

        Assert.assertNotEquals(hash1, hash2);
        Assert.assertTrue(BpmTokenCrypto.verifyAppSecret("same-secret", hash1));
        Assert.assertTrue(BpmTokenCrypto.verifyAppSecret("same-secret", hash2));
    }
}