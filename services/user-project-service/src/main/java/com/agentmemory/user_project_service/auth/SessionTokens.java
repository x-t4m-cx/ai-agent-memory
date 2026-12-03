package com.agentmemory.user_project_service.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Генерация и хэширование токенов сессии.
 *
 * <p>
 * Токен формируется из 32 случайных байт {@link SecureRandom} и кодируется в base64url без выравнивающих символов. В
 * базе данных хранится только SHA-256-хэш токена в шестнадцатеричном виде и короткий префикс для идентификации сессии.
 */
public final class SessionTokens {

    /** Количество случайных байт в токене сессии. */
    private static final int TOKEN_BYTES = 32;

    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();

    private SessionTokens() {
    }

    /**
     * Генерирует новый случайный токен сессии.
     *
     * @param random
     *            источник криптостойкой случайности
     * @return токен в кодировке base64url без выравнивания
     */
    public static String generate(SecureRandom random) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Вычисляет SHA-256-хэш токена в шестнадцатеричном виде.
     *
     * @param rawToken
     *            открытый токен сессии
     * @return 64-символьная строка из шестнадцатеричных цифр в нижнем регистре
     */
    public static String hash(String rawToken) {
        byte[] hash = sha256().digest(rawToken.getBytes(StandardCharsets.UTF_8));
        char[] result = new char[hash.length * 2];
        for (int index = 0; index < hash.length; index++) {
            int value = hash[index] & 0xFF;
            result[index * 2] = HEX_DIGITS[value >>> 4];
            result[index * 2 + 1] = HEX_DIGITS[value & 0x0F];
        }
        return new String(result);
    }

    /**
     * Возвращает префикс токена для сохранения в открытом виде.
     *
     * @param rawToken
     *            открытый токен сессии
     * @param length
     *            желаемая длина префикса
     * @return префикс токена, но не длиннее самого токена
     */
    public static String prefix(String rawToken, int length) {
        int prefixLength = Math.min(Math.max(length, 0), rawToken.length());
        return rawToken.substring(0, prefixLength);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Алгоритм SHA-256 недоступен", exception);
        }
    }
}
