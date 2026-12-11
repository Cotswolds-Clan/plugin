package com.cotswoldsclan.companion.link;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/** The token the plugin makes for a Plugin Link, as docs/api.md describes it. */
final class LinkToken
{
	private static final int BYTES = 32;

	private LinkToken()
	{
	}

	/** 32 random bytes, base64url without padding (43 characters). */
	static String create(SecureRandom random)
	{
		byte[] bytes = new byte[BYTES];
		random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/** SHA-256 of the token's ASCII text, as 64 lowercase hex digits. The only form the Site receives at link time. */
	static String sha256(String token)
	{
		byte[] digest;
		try
		{
			digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
		}
		catch (NoSuchAlgorithmException e)
		{
			// Every Java platform must provide SHA-256.
			throw new IllegalStateException(e);
		}

		StringBuilder hex = new StringBuilder(digest.length * 2);
		for (byte b : digest)
		{
			hex.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
		}
		return hex.toString();
	}
}
