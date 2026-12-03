package com.agentmemory.user_project_service.access;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Генерация и хэширование API-ключей ИИ-агентов.
 *
 * <p>
 * Ключ генерируется криптостойким генератором случайных чисел и кодируется в base64url без выравнивания. В базе данных
 * хранится только SHA-256-хэш ключа в hex-представлении и его первые {@value #PREFIX_LENGTH} символов для
 * идентификации. Открытый ключ никогда не сохраняется.
 */
public final class ApiKeySupport {

    /** Длина случайной части ключа в байтах. */
    public static final int KEY_BYTES = 32;

    /** Длина префикса ключа, сохраняемого в базе данных. */
    public static final int PREFIX_LENGTH = 12;

    private static final String HASH_ALGORITHM = "SHA-256";

    private ApiKeySupport() {
    }

    /**
     * Генерирует новый открытый API-ключ.
     *
     * @param secureRandom
     *            источник криптостойкой случайности
     * @return ключ в кодировке base64url без выравнивания
     */
    public static String generateRawKey(SecureRandom secureRandom) {
        byte[] bytes = new byte[KEY_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Возвращает префикс ключа, сохраняемый в базе данных.
     *
     * @param rawKey
     *            открытый API-ключ
     * @return первые {@value #PREFIX_LENGTH} символов ключа
     */
    public static String prefix(String rawKey) {
        if (rawKey == null || rawKey.length() < PREFIX_LENGTH) {
            throw new IllegalArgumentException("API-ключ слишком короткий для выделения префикса");
        }
        return rawKey.substring(0, PREFIX_LENGTH);
    }

    /**
     * Вычисляет SHA-256-хэш значения в hex-представлении.
     *
     * @param value
     *            значение для хэширования
     * @return 64-символьная hex-строка
     */
    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Алгоритм SHA-256 недоступен", exception);
        }
    }

    /**
     * Сравнивает два хэша за постоянное время, чтобы исключить атаку по времени.
     *
     * @param expectedHex
     *            ожидаемый хэш
     * @param actualHex
     *            проверяемый хэш
     * @return {@code true}, если значения совпадают
     */
    public static boolean constantTimeEquals(String expectedHex, String actualHex) {
        if (expectedHex == null || actualHex == null) {
            return false;
        }
        return MessageDigest.isEqual(expectedHex.getBytes(StandardCharsets.UTF_8),
                actualHex.getBytes(StandardCharsets.UTF_8));
    }
}
