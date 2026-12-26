# Limit the initial release to the Member's own drops and achievements

Keep account linking and the 14 report types that cover the Member's own progress. Defer player kills because the current report identifies another player, and keep diary area and tier without aggregate task counts because those counts alone require `Client.runScript`.

Send nothing about an unlinked account until its Member clicks Link. Once linked, reports are automatic, with no setting per report type, because the install warning covers them.

Keep the install warning broad enough to cover future player kills and trades. [RuneLite reviewers explain](https://github.com/runelite/plugin-hub/pull/22193#issuecomment-7599342812) that existing users see it only at installation, so later releases cannot rely on widening it.
