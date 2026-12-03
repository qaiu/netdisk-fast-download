package cn.qaiu.lz.common.util;

import cn.qaiu.lz.web.model.AuthParam;
import cn.qaiu.util.AESUtils;
import cn.qaiu.util.Base64Decoder;
import io.vertx.core.json.JsonObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 认证参数编解码工具类
 * <p>
 * 编码流程: JSON -> AES加密 -> Base64编码 -> URL编码
 * 解码流程: URL解码 -> Base64解码 -> AES解密 -> JSON解析
 * </p>
 *
 * @author <a href="https://qaiu.top">QAIU</a>
 * @date 2026/2/5
 */
@Slf4j
public class AuthParamCodec {

    private static final String CONFIG_KEY_PATH = "authEncryptKey";
    // 识别升级时保留下来的旧发行版配置；不再使用旧密钥。
    private static final String RETIRED_KEY_SHA256 = "b2c23dd4619534db9831db32be8e699412f1de60138ac37234eaae827ff1bcf4";
    private static final String PROCESS_RANDOM_KEY = generateKey();
    private static volatile String encryptKey = PROCESS_RANDOM_KEY;

    private AuthParamCodec() {
    }

    public static void configure(JsonObject serverConfig) {
        String configuredKey = serverConfig.getString(CONFIG_KEY_PATH);
        encryptKey = selectKey(configuredKey);
        log.info("authEncryptKey: source={}, fingerprint(SHA-256)={}",
                encryptKey == PROCESS_RANDOM_KEY ? "generated (this process only)" : "configured",
                fingerprint(encryptKey).substring(0, 12));
    }

    static String selectKey(String configuredKey) {
        if (StringUtils.isBlank(configuredKey) || RETIRED_KEY_SHA256.equals(fingerprint(configuredKey))) {
            return PROCESS_RANDOM_KEY;
        }
        int length = configuredKey.getBytes(StandardCharsets.UTF_8).length;
        if (length != 16 && length != 24 && length != 32) {
            throw new IllegalArgumentException("server.authEncryptKey must be 16, 24, or 32 UTF-8 bytes");
        }
        return configuredKey;
    }

    static String generateKey() {
        byte[] random = new byte[24];
        new SecureRandom().nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    private static String fingerprint(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static SecretKeySpec asAesKey(String key) {
        // Match CryptoJS: AES key lengths and values are defined by the full UTF-8 bytes.
        return new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "AES");
    }

    public static String getEncryptKey() {
        return encryptKey;
    }

    /**
     * 解码认证参数
     * 解码流程: URL解码 -> Base64解码 -> AES解密 -> JSON解析
     *
     * @param encryptedAuth 加密后的认证参数字符串
     * @return AuthParam 对象，解码失败返回 null
     */
    public static AuthParam decode(String encryptedAuth) {
        return decode(encryptedAuth, getEncryptKey());
    }

    /**
     * 解码认证参数（指定密钥）
     *
     * @param encryptedAuth 加密后的认证参数字符串
     * @param key           AES 密钥（16、24 或 32 个 UTF-8 字节）
     * @return AuthParam 对象，解码失败返回 null
     */
    public static AuthParam decode(String encryptedAuth, String key) {
        if (StringUtils.isBlank(encryptedAuth)) {
            return null;
        }

        try {
            // Step 1: URL解码（兼容：有些框架已自动解码，此处避免再次把 '+' 变成空格）
            String normalized = encryptedAuth;
            if (normalized.contains("%")) {
                normalized = URLDecoder.decode(normalized, StandardCharsets.UTF_8);
            }
            // 兼容 query 参数中 '+' 被还原为空格的情况
            normalized = normalized.replace(' ', '+');

            // Step 2: Base64解码
            byte[] base64Decoded = Base64Decoder.decode(normalized);
            log.debug("Base64解码成功，长度: {}", base64Decoded.length);

            // Step 3: AES解密
            String jsonStr = AESUtils.decryptByAES(base64Decoded, asAesKey(key));

            // Step 4: JSON解析
            JsonObject json = new JsonObject(jsonStr);
            AuthParam authParam = new AuthParam(json);
            log.info("认证参数解码成功: authType={}", authParam.getAuthType());
            return authParam;

        } catch (IllegalArgumentException e) {
            log.warn("认证参数格式无效");
        } catch (Exception e) {
            log.warn("认证参数解码失败");
        }
        return null;
    }

    /**
     * 编码认证参数
     * 编码流程: JSON -> AES加密 -> Base64编码 -> URL编码
     *
     * @param authParam 认证参数对象
     * @return 加密后的字符串，编码失败返回 null
     */
    public static String encode(AuthParam authParam) {
        return encode(authParam, getEncryptKey());
    }

    /**
     * 编码认证参数（指定密钥）
     *
     * @param authParam 认证参数对象
     * @param key       AES 密钥（16、24 或 32 个 UTF-8 字节）
     * @return 加密后的字符串，编码失败返回 null
     */
    public static String encode(AuthParam authParam, String key) {
        if (authParam == null || !authParam.hasValidAuth()) {
            return null;
        }

        try {
            // Step 1: 转换为JSON
            String jsonStr = authParam.toJsonObject().encode();

            // Step 2: AES加密 + Base64编码
            String base64Encoded = AESUtils.encryptBase64ByAES(jsonStr, asAesKey(key));

            // Step 3: URL编码
            String urlEncoded = java.net.URLEncoder.encode(base64Encoded, StandardCharsets.UTF_8);

            return urlEncoded;

        } catch (Exception e) {
            log.error("认证参数编码失败: {}", e.getMessage(), e);
        }
        return null;
    }

    /**
     * 编码认证参数（从JsonObject）
     *
     * @param json 认证参数JSON对象
     * @return 加密后的字符串
     */
    public static String encode(JsonObject json) {
        return encode(new AuthParam(json));
    }

    /**
     * 编码认证参数（从JSON字符串）
     *
     * @param jsonStr 认证参数JSON字符串
     * @return 加密后的字符串
     */
    public static String encodeFromJsonString(String jsonStr) {
        if (StringUtils.isBlank(jsonStr)) {
            return null;
        }
        try {
            JsonObject json = new JsonObject(jsonStr);
            return encode(new AuthParam(json));
        } catch (Exception e) {
            log.error("JSON解析失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 验证加密的认证参数是否有效
     *
     * @param encryptedAuth 加密后的认证参数
     * @return true 如果可以成功解码
     */
    public static boolean isValid(String encryptedAuth) {
        return decode(encryptedAuth) != null;
    }

    /**
     * 快速构建并编码认证参数
     *
     * @param authType 认证类型
     * @param token    token/cookie/credential
     * @return 加密后的字符串
     */
    public static String quickEncode(String authType, String token) {
        AuthParam authParam = AuthParam.builder()
                .authType(authType)
                .token(token)
                .build();
        return encode(authParam);
    }

    /**
     * 快速构建并编码用户名密码认证
     *
     * @param username 用户名
     * @param password 密码
     * @return 加密后的字符串
     */
    public static String quickEncodePassword(String username, String password) {
        AuthParam authParam = AuthParam.builder()
                .authType("password")
                .username(username)
                .password(password)
                .build();
        return encode(authParam);
    }
}
