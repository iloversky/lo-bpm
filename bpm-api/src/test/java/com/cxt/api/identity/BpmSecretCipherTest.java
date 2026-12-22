package com.cxt.api.identity;

import org.junit.Assert;
import org.junit.Test;

/**
 * B-02 凭据加密测试。
 */
public class BpmSecretCipherTest {

    @Test
    public void encryptAndDecryptRoundTrip() {
        BpmSecretCipher cipher = new BpmSecretCipher("test-key");
        String plain = "s3cr3t-密码-123";
        String enc1 = cipher.encrypt(plain);
        String enc2 = cipher.encrypt(plain);
        Assert.assertTrue(enc1.startsWith("enc:v1:"));
        Assert.assertNotEquals(plain, enc1);
        Assert.assertNotEquals(enc1, enc2);
        Assert.assertEquals(plain, cipher.decrypt(enc1));
        Assert.assertEquals(plain, cipher.decrypt(enc2));
    }

    @Test
    public void plainAndNullPassThrough() {
        BpmSecretCipher cipher = new BpmSecretCipher("test-key");
        Assert.assertNull(cipher.encrypt(null));
        Assert.assertEquals("", cipher.encrypt(""));
        Assert.assertEquals("plain", cipher.decrypt("plain"));
        Assert.assertNull(cipher.mask(null));
        Assert.assertEquals("******", cipher.mask("anything"));
    }

    @Test
    public void alreadyEncryptedValueIsNotDoubleEncrypted() {
        BpmSecretCipher cipher = new BpmSecretCipher("test-key");
        String enc = cipher.encrypt("abc");
        Assert.assertEquals(enc, cipher.encrypt(enc));
    }

    @Test
    public void wrongKeyCannotDecrypt() {
        BpmSecretCipher cipher1 = new BpmSecretCipher("key-1");
        BpmSecretCipher cipher2 = new BpmSecretCipher("key-2");
        String enc = cipher1.encrypt("abc");
        try {
            cipher2.decrypt(enc);
            Assert.fail("should fail");
        } catch (BpmIdentityException e) {
            Assert.assertEquals(BpmIdentityException.CODE_CONFIG_ERROR, e.getCode());
        }
    }
}