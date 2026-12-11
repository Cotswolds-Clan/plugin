package com.cotswoldsclan.companion;

import java.awt.BorderLayout;
import javax.swing.JLabel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

class CotswoldsCompanionPanel extends PluginPanel
{
	private final JLabel status = new JLabel("Not linked");

	CotswoldsCompanionPanel()
	{
		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(10, 10, 10, 10));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Cotswolds Companion");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(ColorScheme.BRAND_ORANGE);
		title.setBorder(new EmptyBorder(0, 0, 8, 0));

		status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		add(title, BorderLayout.NORTH);
		add(status, BorderLayout.CENTER);
	}
}
