package com.cotswoldsclan.companion.link;

import java.security.SecureRandom;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class LinkTokenTest
{
	@Test
	public void matchesTheWorkedExampleInTheApiDoc()
	{
		SecureRandom counting = new SecureRandom()
		{
			@Override
			public void nextBytes(byte[] bytes)
			{
				for (int i = 0; i < bytes.length; i++)
				{
					bytes[i] = (byte) i;
				}
			}
		};

		String token = LinkToken.create(counting);

		assertEquals("AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8", token);
		assertEquals("ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0", LinkToken.sha256(token));
	}

	@Test
	public void makesA43CharacterBase64UrlTokenEachTime()
	{
		SecureRandom random = new SecureRandom();
		String first = LinkToken.create(random);

		assertTrue(first.matches("[A-Za-z0-9_-]{43}"));
		assertNotEquals(first, LinkToken.create(random));
	}
}
