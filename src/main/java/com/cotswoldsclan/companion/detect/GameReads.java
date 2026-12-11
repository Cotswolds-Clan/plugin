package com.cotswoldsclan.companion.detect;

import javax.annotation.Nullable;
import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;

/** The client's widgets, vars and scripts, as the detectors read them. Read on the client thread. */
public interface GameReads
{
	/** A widget's text, by its gameval {@code InterfaceID} component, or null if it isn't loaded. */
	@Nullable
	String widgetText(int component);

	int varbit(int varbit);

	int varp(int varp);

	/** Runs a client script that takes no arguments and returns the int it leaves on the stack. */
	int intScript(int script);

	static GameReads of(Client client)
	{
		return new GameReads()
		{
			@Override
			public String widgetText(int component)
			{
				Widget widget = client.getWidget(component);
				return widget != null ? widget.getText() : null;
			}

			@Override
			public int varbit(int varbit)
			{
				return client.getVarbitValue(varbit);
			}

			@Override
			public int varp(int varp)
			{
				return client.getVarpValue(varp);
			}

			@Override
			public int intScript(int script)
			{
				client.runScript(script);
				return client.getIntStack()[0];
			}
		};
	}
}
