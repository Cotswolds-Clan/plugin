package com.cotswoldsclan.companion;

import com.cotswoldsclan.companion.link.LinkView;
import java.awt.BorderLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

class CotswoldsCompanionPanel extends PluginPanel
{
	private static final String GATED_MESSAGE = "Cotswolds Companion only works for members of the Cotswolds clan.";

	private final JLabel status = new JLabel();
	private final JButton linkButton = new JButton("Link");

	private boolean gateOpen;
	private LinkView link = LinkView.of(LinkView.Phase.OFF);

	CotswoldsCompanionPanel(Runnable onLink)
	{
		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(10, 10, 10, 10));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Cotswolds Companion");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(ColorScheme.BRAND_ORANGE);
		title.setBorder(new EmptyBorder(0, 0, 8, 0));

		status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		status.setVerticalAlignment(JLabel.TOP);

		linkButton.setFocusPainted(false);
		linkButton.addActionListener(e -> onLink.run());

		JPanel body = new JPanel(new BorderLayout(0, 8));
		body.setBackground(ColorScheme.DARK_GRAY_COLOR);
		body.add(status, BorderLayout.NORTH);
		body.add(linkButton, BorderLayout.CENTER);

		add(title, BorderLayout.NORTH);
		add(body, BorderLayout.CENTER);
		render();
	}

	/** Call on the Swing thread. */
	void setGateOpen(boolean open)
	{
		gateOpen = open;
		render();
	}

	/** Call on the Swing thread. */
	void showLink(LinkView view)
	{
		link = view;
		render();
	}

	private void render()
	{
		// HTML so the text wraps to the panel's width.
		status.setText("<html>" + (gateOpen ? message(link) : GATED_MESSAGE) + "</html>");
		linkButton.setVisible(gateOpen && link.canLink());
	}

	static String message(LinkView view)
	{
		switch (view.getPhase())
		{
			case REQUESTING:
				return "Asking the Cotswolds site for a link code…";
			case CODE:
				String code = escape(view.getCode());
				if ("link_command".equals(view.getHint()))
				{
					return "Your code is <b>" + code + "</b>. Type <b>/link " + code + "</b> in the Cotswolds Discord.";
				}
				return "Your code is <b>" + code + "</b>. Confirm it in the Discord DM from the Cotswolds bot, "
					+ "or type <b>/link " + code + "</b> in Discord.";
			case LINKED:
				return "Linked as " + escape(view.getName());
			case UNLINKED:
				return "Link your account";
			case DECLINED:
				return "The link was declined in Discord.";
			case REFUSED:
				return refusal(view.getReason());
			case EXPIRED:
				return "The code expired. Ask for a new one.";
			case RETRYING:
				return "Can't reach the Cotswolds site. Trying again…";
			case FAILED:
				return "The Cotswolds site couldn't make a link code. Try again.";
			case OFF:
			default:
				return "";
		}
	}

	private static String refusal(String reason)
	{
		if (reason == null)
		{
			return "The link was refused.";
		}
		switch (reason)
		{
			case "not_member":
				return "Only Cotswolds Members can link an account.";
			case "not_your_rsn":
				return "That name isn't one of your RSNs. Ask a Steward to add it with <b>/rsn add</b>.";
			case "linked_elsewhere":
				return "This account is already linked to someone else.";
			default:
				return "The link was refused.";
		}
	}

	private static String escape(String text)
	{
		return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
