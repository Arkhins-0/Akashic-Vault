package com.arkhins.akashic.update

/** One part of a version's changes: its name (none for a short list) and its lines. */
class ChangeGroup(val title: String?, val lines: List<String>)

/** One version: its number, the day it came out ("13 Dec 2026", empty when not out yet) and what changed. */
class Release(val version: String, val date: String, val groups: List<ChangeGroup>) {
    val released: Boolean get() = date.isNotEmpty()
}

/**
 * What changed in each version, newest first, for the What's new sheet. A version's text is a part's
 * name on a line of its own, then its changes as "- " lines. Add the new version on top with every
 * release, with the same words as its notes on GitHub.
 */
object Changelog {
    /** Changes in the test build that no release has yet: shown on the alpha only, above the releases. */
    private val next = release("Next", "") { "" }

    private val releases = listOf(
        release("1.4.7", "24 Dec 2026") {
            """
            Yggdrasil
            - Hide someone: on their edit page, under On the map, hide just them (they show as a "?") or their whole line. A tree's tab can hide the whole tree. Everything hidden is listed under the three dots, in Hidden, to tick and show again.
            - The check-up lists the people of each check. A tap shows them on the map, lit up, with the question at the foot: the map still moves, and Back is the list again, where you left it.
            - One birthday check: anyone missing the day, the month or the year, with what's known and what's missing beside each name.
            - Typing a birthday or a passing day no longer jumbles the numbers.
            - Moving someone's family to its own tree keeps a marriage inside the family, such as an uncle married to a niece.
            - No more gaps between families on the map, and it zooms out much further.
            - Circles have the sky behind them, and their faces and badges are no longer cut off.
            - Find someone counts a person who stands in two trees once.
            Windows (beta)
            - The map zooms out much further, and whoever is hidden stays off the map.
            """
        },
        release("1.4.6", "22 Dec 2026") {
            """
            Yggdrasil
            - Each tree stands on its own coloured ground, with its name on a tab at the top, and the trees stand closer together.
            - Hold a tree's tab and drag to put the whole tree anywhere on the map: under another, beside it, wherever it reads best. It never lands on another tree, and it stays where you put it on every device.
            - Tap a tree's tab to give it a name and a colour of your own. Your own tree can be named too. An empty name brings the app's own back.
            - Tidy the trees, under the three dots, packs them to the shape of your screen. It can be undone.
            - Hold a person to start their family's tree or move their family to another.
            - Windows: the same grounds and tabs. Click a tab to name and colour a tree, drag it to move the tree, and Tidy is in the top bar.
            """
        },
        release("1.4.5", "22 Dec 2026") {
            """
            Photos
            - The corner button in the photo pull-up opens Android's own photo picker again, as it did before.
            """
        },
        release("1.4.4", "22 Dec 2026") {
            """
            Yggdrasil
            - Merge two trees into one. Tap a tree's name on the map and pick "Merge into": everyone moves over, and whoever stood in both trees is one person again, with their parents, marriages, children and photos from both. Someone who stands in both trees has the same choice on their page. It can be undone.
            - Circles: a tap on a face shows who they are and what they are to you, with an arrow to their page. A tap anywhere else puts it away, and Back from their page returns to the circles, on the same person.
            - With a person open, the faded people on the map are no longer cut off at the top: the tag over a photo and the link sign show whole.
            Windows (beta)
            - A tree's name on the map opens "Merge into" there too.
            - Fixed: the app closed by itself after a change to the tree (someone added, edited or removed).
            """
        },
        release("1.4.3", "22 Dec 2026") {
            """
            Windows (beta)
            - A new Windows app, with a window made for a big screen: a sidebar, each list with its details beside it, and sheets that rise from the foot.
            - Add, change and delete everything the vault keeps. What you delete goes to the Bin, and Undo brings it straight back.
            - Yggdrasil is a map to drag and zoom, with a minimap. Add, edit and marry people on it, and undo the last change.
            - Settings: the theme and the sky, sync, auto-lock, the master password and the recovery code.
            - It is a beta for now, a zip on the website and with the beta release on GitHub: unzip it and run AkashicVault.exe.
            """
        },
        release("1.4.2", "22 Dec 2026") {
            """
            Yggdrasil
            - Marry two people who are already in the tree: add a spouse, type the name, and pick them from the list under it. Two sisters can have the same husband, and a niece her mother's brother.
            - Anyone can be picked, a father or a grandparent too; the app asks first for close family.
            - Brothers and sisters keep their birth order. A husband and wife who can't stand side by side get a marriage line that goes round the others and steps over the lines it crosses; a divorced couple's is dashed.
            - Someone married to their niece or nephew stands in that row beside them, and children are always below both parents.
            - "Links" on a person lists their husband or wife, parents and children, each with a way to disconnect a tie that was never true. Nobody is taken out, and it can be undone.
            - Add relative is a short list of rows.
            """
        },
        release("1.4.1", "20 Dec 2026") {
            """
            Values
            - A database URL with or without its SSL settings (sslmode, channel_binding) counts as the same database, and the order of its settings no longer matters anywhere in a project.
            Check-up
            - Home's Check-up number is now the same as the Check-up page's: it leaves out what you ignored.
            - Where a value lives names each place in full: the app of a project with several apps, and the environment of a .env file, or "no environment" when it has none.
            Yggdrasil
            - A person opens in a panel that rests at their birth date, with the map above it; pull it up for the rest. The person moves to the middle of the map, and the way from you to them is drawn in green.
            - Back goes to the person opened before, and before that, one by one.
            - Tapping someone in a person's small family tree opens them the same way.
            - The panel is plain rows instead of cards and tiles; photos are a strip, and a long way to someone gets its own row.
            - Husband and wife always stand side by side, also when one of them married more than once.
            - A child added as one parent's alone stays theirs alone, and "Child of" on a person's page changes whose child they are.
            - A birthday can be a day and month without the year, and linking a contact brings its birthday in.
            - Searching contacts keeps the list at the top of the sheet.
            - Start a relative's own family tree beside yours: they stand in both, joined by a faint line that turns clear when they're opened, and "See both" zooms out to show the two trees.
            - Move a relative's family already in your tree to their own tree, picking who goes; anyone married into both sides stays unless picked.
            - Unlink someone from the other tree, link two people as the same person, or tap a tree's name to take the whole tree out.
            - Personal IDs show as rows like the cards, or as the real-looking cards stacked in a wallet to swipe through.
            - Moving a relative's family can take their own spouse and children too.
            - Coming back from editing someone keeps the map where you left it.
            - A small map in the corner when the tree is bigger than the screen: drag its box, tap to jump, double-tap to see everyone. It can be turned off in the ⋯ menu.
            - Friends, business partners, colleagues, neighbours and mentors stand beside the person they belong to, shown with the Friends and Work chips. Tags mark people, and a tag's chip dims the rest.
            - Circles: you in the middle, with rings for close family, the wider family, friends and work.
            - Tree check-up from the ✓ at the top: missing photos, birthdays, genders, phones, unknown people, birth order, a contact's different birthday and possible duplicates, filled in one by one. "Not known" goes to an ignore list, with rules such as no phone asked for people who have died.
            - Save the tree as GEDZIP with its photos, as an Akashic family file locked with a password, or as a spreadsheet, for everyone, one side or one tag.
            - Bring in GEDCOM, GEDZIP, a family file or the contacts' relation fields, with a look at what's new and a pick where a detail differs before anything changes.
            - The eye, add and edit buttons on a person's panel line up at the right again.
            - The tree is centred: each couple stands over the middle of their own children, and each family's children keep together, with a little room between families.
            - Moving someone's family has All and None for each group. For an aunt, uncle or cousin only their own husband or wife and children are offered, never your own family or you.
            Also
            - The lock screen's count is the same as Home's: contact labels aren't counted as items.
            """
        },
        release("1.4.0", "19 Dec 2026") {
            """
            Zips in your own storage
            - Source zips can go to your own Google Drive, in a hidden app folder only Akashic sees, or to your own S3 bucket: Cloudflare R2, Backblaze B2, Wasabi or AWS.
            - Pick where zips go on the zips page. The Akashic account is now an option there, not a must.
            Photos
            - A photo picker inside the app: your recent photos and albums in a grid, after one Allow. With some photos allowed, More photos adds others. The gallery app is still a tap away.
            Free plans
            - An alert when a Neon project nears its free storage or compute, and when a Supabase project is paused or unhealthy.
            Values
            - A database URL with the same settings in another order counts as the same value.
            - In the value map, open several places at once to compare; the part that differs is marked in red.
            Linking services
            - Adding a service to a project only links it. Get from Neon, Supabase and the rest brings values, and you tick which ones, or none.
            Charts
            - Neon: one chart of storage over time for all projects on the Neon page, and each project's own chart and figures on its page.
            - Vercel: deploys per day on a project's page. Supabase: requests over the last week.
            - Press and drag on a chart to read a day.
            What's new
            - Lists every release, so the newest version is at the top.
            """
        },
        release("1.3.0", "18 Dec 2026") {
            """
            Sync on Cloudflare
            - A new sync server: your vault now syncs through Akashic's own server on Cloudflare. The first sync brings your copy over by itself; after that only what changed travels.
            - Picks up where it stopped: a first sync on a slow line sends small batches and carries on from where it was.
            Source code in the cloud
            - Zips of each app's code: upload a zip of an app's source and keep its last 3 versions. They live only in the cloud, sealed with their own key, never on the device or in a backup. Download or delete any of them, and see the space used.
            More than one account
            - GitHub, Vercel and Google (Firebase): sign in to several accounts and switch from the Accounts button on each page.
            A new look
            - Tiles at the top of every page: the service pages, an app's page, Check-up and the settings pages show what matters first.
            - A card's page: CVV, PIN and dates as tiles, and a flip button that turns the card over to show its grid.
            - The Cards list: only the stack scrolls, opening one card at a time; the top of the page stays still.
            Also
            - Importing a password export again only adds new logins and updates changed passwords; an older export never puts back an old password.
            - The gallery button opens the phone's own gallery.
            """
        },
        release("1.2.0", "18 Dec 2026") {
            """
            People and papers
            - Contacts: people with their numbers, birthdays and labels, with optional sync to Google Contacts.
            - Personal IDs and vehicles: Aadhaar, PAN, licence, passport and certificates with their scans; a vehicle's RC, insurance, PUC, tax and service history.
            - Yggdrasil, the family tree: a map of your family with you in the middle. Several marriages, search, a view from anyone's side, and sharing as a web page or a GEDCOM file.
            Hard to lose
            - Undo and a bin: deleted items wait 30 days before they go for good.
            - Restore points: up to 12 earlier copies of the vault, kept daily and before a sync, an import or a big delete.
            - Earlier passwords: each login remembers its last 10.
            - Leak check: finds passwords that appear in known breaches. Only the first five characters of each password's hash leave the device.
            - Emergency sheet: a page to print with your recovery code.
            Also
            - Passkeys on Android 14 and later, and fingerprint unlock when filling in other apps.
            - New card and vault pages, and real logos for more services.
            - Sync no longer fails on large vaults, and a sync that was only interrupted isn't shown as an error.
            """
        },
        release("1.1.0", "16 Dec 2026") {
            """
            Scrolling
            - Cards stack at the top and bottom edges while scrolling, darkening and softening as they go behind. A switch for it in Motion and haptics.
            - Line numbers in multi-line values and in the JSON view.
            Changes and sync
            - Blank lines around a value no longer count as a change, and the newer change wins when syncing.
            Also
            - Project map: pinch and drag work when a finger starts on a node.
            - A faster Passwords list, Google stacks with the Google logo, code cards that change by swipe only, and a tap on a logo opens the picture.
            - An animated start screen, firmer cards in sheets, clearer error reports and a Sky time setting.
            Unlock
            - The fingerprint prompt opens by itself each time you open the app or unlock your phone into it, with no need to tap the fingerprint first.
            - A new unlock screen: the app icon in the middle, a big fingerprint button, and the Unlock button only once you type.
            Encode and decode
            - A new page, from the square beside the Vault search: Base64, Base64 URL, hex, URL, JWT, HTML, Unicode and binary, both ways. Decoding finds the format by itself, and shows what a decoded key or file holds.
            - Each conversion is kept in a history on this device only, sealed with your vault and left out of backups and sync. Tap one to use it again, select some to delete, or clear them all.
            Tabs
            - Home's alerts, checkup and lock, and the Codes tab's Add, sit in the search row. The Vault tab has no picture at the top.
            Living sky
            - Hills, sun, moon, stars and birds behind the pages, following the time of day. Text and cards switch between light and dark with the sky so they stay readable.
            - Turn it off, or keep it to the unlock screen or the four tabs, in Appearance.
            Floating
            - Rows float on their own cards, with no lines between them. Notes have a thin border in their colour.
            - The tab bar floats at the foot of every page, also inside one. It slides away while you scroll down and comes back as you scroll up.
            - Rows grow in as they scroll into view, with a light tick each. Motion and haptics, in You, sets the ticks' strength or turns any of it off.
            Cards and logins
            - A card page shows the card with its chip, and a white Expires soon tag.
            - A login with 2FA opens on its live code, in the site's colour. Tap to copy, hold to open the code's page.
            Keeps going
            - A sync, sign-in, save or list you start keeps going when you leave its page, and its spinner is still there when you come back. Locking the vault stops it.
            Logos
            - An env set for another service shows that service's logo, such as Render or Railway.
            - New logos: Akamai and Linode, Algolia, Appwrite, Bun, Clerk, Cloudinary, Coolify, Koyeb, Mailgun, PlanetScale, PocketBase, Pusher, Replicate, Turso and Upstash.
            Pictures
            - The picture page lists only the pictures you uploaded. Icons fetched from a login's website stay on that login.
            - Long-press a picture to delete it, also one in use: it asks first, and the items go back to their logo or letter.
            Logos
            - Logos for Airtel, Fi, FamApp, Samsung Wallet and Jio, on their UPI apps and banks.
            - Logos for 31 more banks and apps: SBI, PNB, Canara, Union Bank, Yes Bank, IndusInd, IDFC FIRST, Amazon Pay, super.money, Maestro and more.
            Themes
            - The card at the top of Home takes the theme's colour.
            Dark mode
            - Logos keep their own colours in dark mode. Only black or grey parts turn white, like GitHub's and Apple's; Firebase, Discord, PayPal, Stripe, Netflix and 21 others no longer lose a coloured part.
            - With Dark or OLED chosen, the status bar's clock and icons are white, also when the phone itself is in light mode.
            Vercel
            - Encrypted values show and compare again. Vercel stopped sending them in its list, so they looked hidden; only Sensitive ones are.
            - Values that become readable again don't count as changed, so no "changed on Vercel" alert for values nobody touched.
            Firebase
            - A pasted service account key is named after its project, like my_app_service_account.json.
            - A service account key with line breaks inside its private key is known as one: the Server page shows it, and the checkup no longer says the project has none.
            """
        },
        release("1.0.0", "15 Dec 2026") {
            """
            Checked against each platform's current documentation
            - Firebase: the service account key belongs to the whole project, so only the project's Server config asks for it and an app's page no longer does. Pasting into a Firebase set no longer offers its other apps as environments.
            - A file kept in a config is shown as plain JSON, and a long value scrolls inside its box.
            - A Firebase project with no service account key is listed under To check, and its Server config says so.
            - A service's tile shows its real logo in its own colours, on the same tile colour as before. In dark mode a black logo, like GitHub's or Vercel's, is drawn in white.
            - Icons: Coinbase, Zoom, cPanel and Google Pay show their mark, not their name. The small picture badge on an icon goes away once a picture is set.
            - API keys: a row now says whether a GitHub token is Classic or Fine-grained. Cloudflare tokens are told apart as a user token, an account token or the global key, and Supabase keys as Secret or Publishable.
            - Vercel: hidden values are called secret, as Vercel now names them.
            - Netlify: a site's Preview server values show as their own context.
            Website icons (off until you turn it on)
            - Settings, Security, Website icons: a login with no icon can ask its own website for one. The page says what the website then sees: your device's address, and nothing from the vault. No icon service is used.
            Tokens on your services
            - Settings, Security, Tokens on your services: the tokens Vercel, Cloudflare and Neon list for your account, by name, with when each was made and last used. Never the token itself.
            - A token made after the first look shows as an alert, "New token on Vercel". GitHub, Supabase and Netlify don't let an app list tokens, and the page says so.
            Smaller steps
            - GitHub: Turn on now turns on secret scanning and push protection from Akashic. It opens GitHub's page only when the token may not change the repo.
            - Checkup: what you ignore is kept in the vault, so it is ignored on your other devices too.
            - Compare: full values are shown and hidden with the eye beside the summary.
            - A long press on a row copies its line.
            - Words: a saved group of values is called a config, and what it holds are values.
            Feedback
            - Feedback goes to the developer's private inbox on akashic.arkhins.com, not to a public GitHub issue. Sending on GitHub is still there.
            - The version is three numbers now, with the build after a plus sign: 1.0.0+a347d5f.
            Get from your services
            - Neon cards have Get from Neon: each branch not saved yet comes as a config, with its connection.
            - A Supabase or Cloudflare card typed by hand has Get from too: the project, Pages project or Worker of that name is looked for in your account.
            - A Vercel project's page lists what Vercel holds outside the three environments, by name: custom environments and variables the team shares. They stay on Vercel.
            - Signing files: the steps for a build server say that the keychain password is a secret of its own, name a macOS profile .provisionprofile, and say which Windows certificates the .pfx steps work for.
            Signing keys
            - A keystore made in Akashic is now known as a keystore when its file is pasted into a set: the set shows its Keystore section and offers the password and alias. Names made for a keystore, such as KEYSTORE_BASE64, are known before they hold anything: the set offers this project's keystore, or any saved one, to fill the file, password and alias. A pasted google-services.json goes in the Android set only: no other environment is offered for it, and it is kept even when its values are already there. A keystore that isn't saved as a keystore file is marked to check, and so is a keystore or google-services.json name that holds nothing yet, on the set's page and in the checkup. A service account key pasted into a Firebase set, as JSON or as base64, is kept as JSON under its file's name, such as my_project_FIREBASE_SERVICE_ACCOUNT.json; the name can be changed. Search finds a set by any variable name in it, and by a site's address, notes, a keystore's alias and values that aren't secret; results are grouped by kind. An empty GOOGLE_SERVICES_JSON is filled the same way, from a Firebase Android set that keeps the file. A set whose names have no value here yet now says Same names as GitHub, and Compare counts them as no value, not as differing
            """
        },
        release("0.0.0.6", "15 Dec 2026") {
            """
            Signing keys
            - Pasting a keystore file into the names GitHub hides now offers to fill its store password, alias and key password too, from the saved keystore with the same file or by opening the new one

            Autofill
            - Akashic can be this device's autofill app: where an app or a site asks for a sign-in, tap a saved login under the box
            - After a sign-in, Android asks whether to save the password in Akashic, or to update the one that changed
            - A login is offered at a tap only on the site it was saved for; while the vault is locked the list shows Unlock Akashic first
            - Turn it on under You, Autofill

            Passwords
            - A sort button: A to Z, Z to A, Newest first or Changed last
            - After an import, the page lists the logins it added

            UPI apps and passcodes
            - UPI apps: Google Pay, PhonePe, Paytm and the rest, each with its UPI IDs, the bank and UPI PIN behind each ID, UPI numbers, the registered mobile and the app's own passcode
            - An app's page puts the ID to pay first, with one tap to copy it, a QR code any UPI app can scan, and one copy of what a payer needs (never a PIN)
            - A UPI ID's ending fills its app in
            - Passcodes: the PIN or passcode an app or a site asks for, like DigiLocker's security PIN or a bank app's MPIN, several to an app, hidden until shown

            Money
            - Cards: each drawn as the card, in its bank's colour with its logo, the number hidden but for the last four digits
            - A card keeps its number, name, expiry, CVV, PIN and the number to call if it is lost; Visa, Mastercard, RuPay and the rest are read from the number
            - Bank accounts: number, IFSC, branch, UPI ID, customer ID, MICR, SWIFT and contacts, with one tap to copy what a payer needs
            - Indian banks and the foreign banks with branches in India are known by name, and an IFSC fills its bank in

            Every page
            - Pull a page down to refresh it: a page that reads from a service loads again, any other syncs your vault
            - A list that takes a moment shows the shape of its rows while it loads, in place of a spinner

            Start
            - The app opens straight from the boot screen, which now shows the finished icon; the drawing that played after it is gone

            A code's page
            - Redesigned: the platform's own card leads, in its colour, with the logo, the account, the code, the seconds left as a ring and a Copy button
            - What kind of code it is sits under it as three small tiles, and the recovery codes have a card of their own with a line for how many are left
            - New key: on a code's edit page the key is a line of dots with an eye to show it and a pencil to change it, for when the site reset two-factor sign-in. Scan the new QR code, pick a picture of it or paste the key; the new code shows first, to type on the site
            - The old key is kept on the code's page until you forget it, and can be put back
            - After a new key the app asks for the new recovery codes

            Sorting codes
            - A sort button beside "All codes": as added, A to Z, Z to A, or your own order, dragged into place by a handle
            - A platform's card opens on the account you looked at last, also after the app was closed

            Icons
            - The logo list in the Icon sheet shows five and a half rows and scrolls inside itself, so "Use the letter" and your uploaded pictures are right below it. The logo in use comes first

            Several accounts on one platform
            - Accounts of the same platform (three GitHubs, two Googles) are one stack, told apart by the email each was saved with
            - Grid: one tile for a platform with a count; on the big card the email in use sits in the middle, swipe up or down for the next. A chevron marks a card with more, and every card is one size
            - List: one card for a platform, each account with its code and next code, and one timer for the card
            - On a code's page the platform's other emails sit above and below; swipe to move to one, or tap the email to list them all with their codes
            - A long email loses its middle, so its start and the part from the @ stay readable

            Codes
            - The banner over the grid wears the service's colour, with its logo on a white circle, the code, and the seconds left at the left
            - Logos in their own colours, like Google's four-colour G
            - A picture you uploaded colours its own banner
            - A picture you uploaded fills its circle, with the service's own logo small at its bottom right
            - "New" goes the moment a code is first copied, and doesn't come back
            - Home and You say the same number of items

            Pictures
            - Tap any picture or icon to see it large
            - A page only shows its picture now; changing it is under the pencil
            - SVG pictures can be uploaded, and a photo of any size

            Codes again
            - The list is compact: one line with the code at the right, the time along the bottom
            - Logos that drew wrong on phones (Discord, Epic Games, WhatsApp) are fixed
            - The logo picker shows every logo, not only the first 20
            - Neon and Oracle logos, and Google Pay's own four-colour mark
            - Logos that came out black (WhatsApp, Telegram, Instagram, Gmail and more) have their colours

            Vault
            - Firebase projects and Windows apps have tiles of their own, outside Cloud configs
            - Supabase, Neon, Cloudflare and Netlify have tiles of their own too, each with its own fields
            - A GitHub token is tagged Fine-grained or Classic, and a Stripe key Live or Test, from how it starts

            Projects
            - An app's page has Hosting (Vercel, Netlify, Cloudflare) and Services (Firebase, Supabase, Neon and others), each with its own add button
            - Adding a service asks how: pick it from your account, link one already saved, or type it in
            - Get from GitHub, Vercel, Netlify or Cloudflare, right on the app's page: variables come with their values, secrets as names to fill in
            - Before it saves, it lists every name it found: each variable with its value, each secret marked
            - An app says what it is built for (web, Android, iOS and macOS, Windows, Linux, Flutter), guessed from its GitHub repo, and its page shows which files each one still needs

            Config files
            - Besides .env: local.properties for Android, .xcconfig for iOS and macOS, and flat JSON for Flutter and .NET
            - A pasted or picked file is recognised by its name or its text; Copy and Save file write it back in its own format
            - sdk.dir and other paths of this computer stay on this computer, never sent to GitHub or hosting
            - A file can have its own name, such as gradle.properties or keystore.properties, and goes by it everywhere
            - A local.properties, a gradle.properties and a .env of one app are separate files: the checkup no longer says one is saved twice
            - What a build reads (local.properties, .xcconfig, JSON) is never called missing from the hosting on the value map
            - A .env value's own page has one "Goes to" choice: All, GitHub, Vercel or Local. One for GitHub alone is never called missing on the hosting; one for Vercel alone is called missing there even when GitHub has it
            - A value's own page lists the places that lack it, each with "Not needed", as the value map does
            - Value map: tap a key, then Not needed beside a place that shouldn't hold it. It stops showing as missing there, and Undo brings it back

            Signing files
            - Apple .p12 and Windows .pfx certificates, App Store Connect keys (.p8) and provisioning profiles, beside keystores
            - A profile shows its app ID, team, kind and devices, and warns before it expires like a certificate does
            - Use it in CI: each file's secrets under the names the usual guides use, and the commands that put it to use
            - The GitHub card is called GitHub, and its name opens the repo's page
            - Saving from a service's page offers the project you came from first
            - The repo's latest GitHub release sits at the foot of the app's page

            Services
            - Netlify: sign in with a token, see your sites, and save a site's variables for each deploy context
            - Cloudflare storage: R2 buckets and their folders, D1 tables and rows, and Workers KV keys and values
            - Cloudflare, Neon and Supabase show your name, and the email only when there is no name

            Alerts
            - A check every hour, also while Akashic is closed or locked. It is off until you turn it on under Notifications
            - Notifications shows whether the device lets Akashic run in the background, asks Android to allow it, and opens the battery saver and autostart pages

            Help
            - Guide: everything Akashic does, each with a small picture and a button that takes you there
            - Questions with short answers, and a Feedback page
            - A new vault opens on a short tour, "How Akashic works"
            - About is one card: what's new on top, the links in their own colours under it

            Windows app
            - A layout made for a computer: a sidebar, a list, and the chosen item beside it
            - Click a value to copy it, right-click for more, and search everything with Ctrl K
            - Keyboard: Ctrl 1 to 9 for the sidebar, arrows and Enter in a list, Ctrl L to lock

            And
            - Home and Account say when the vault last synced
            - What's new: this page, from the You tab and after each update
            - The opening animation plays smoothly from start to end
            """
        },
        release("0.0.0.5", "13 Dec 2026") {
            """
            One card per place
            - Home and Vault show a Vercel project, a Firebase project or a repo's Actions as one card, with its environments or apps as chips
            - Opening a place shows all of it on one page: what every part shares on top, then each part with only its own values
            - A project is laid out as its apps, and each app as its hosting, its repo and its secrets

            Values that match are found for you
            - Empty names are filled from your vault when a .env or another place of the project holds the same name
            - While you type or paste, Akashic says when the same name holds another value elsewhere, or the value is saved under another name
            - Checkup lists every set that can be filled

            Firebase
            - iOS apps: open or paste a GoogleService-Info.plist and its values fill in
            - A Firebase app can have a name of its own, and Android, iOS and web apps wear their own icons

            Vercel
            - A project deleted on Vercel is noticed, its sets are kept as your copy, and Checkup lists it
            - The Vercel and GitHub pages work the same way, under Connected services on the You tab

            And
            - A value's row is one line: its name and value, with marks for what it is and where else it lives
            - The update sheet shows release notes with headings, lists and bold text
            """
        },
        release("0.0.0.4", "13 Dec 2026") {
            """
            Keeping GitHub and Vercel in step
            - Akashic checks GitHub and Vercel in the background, and a set changed there shows on Home with Pull, Push mine or Choose
            - You see every move before anything happens
            - Secrets the services never show come in as names: paste their values one by one, or a whole .env

            GitHub
            - A repo's secrets and variables for the whole repo and each environment, saved in one tap
            - Workflows: secrets a workflow uses that aren't set, and secrets no workflow uses
            - Leaked secrets: GitHub's alerts, with the vault item the leaked key matches
            - The account's SSH, signing and GPG keys, marked when the vault holds them

            Vercel
            - Each environment and preview branch with its values and how it stands against the vault

            Linked values and Checkup
            - One value is found everywhere it lives, whatever it's called, and shows where else it is
            - Checkup lists errors, things to check and what's kept apart
            """
        },
        release("0.0.0.3", "13 Dec 2026") {
            """
            Sync with GitHub and Vercel
            - Each set shows what changed here, what changed there and what changed on both, and asks about every conflict
            - A value removed on one side: send it back, remove it here too, or keep it marked as removed

            Vercel
            - Your projects with their domains and deployments
            - Connect a Vercel project to an Akashic project, and it shows as hosting under its repo

            And
            - A page with all your GitHub repos and their branches
            - Each Android app in a Firebase set can have its own icon
            - Pasted JSON no longer gets blank lines between rows
            """
        },
        release("0.0.0.2", "12 Dec 2026") {
            """
            A new look
            - Every page rebuilt around icons, tiles and colour, with fewer rows of words
            - The Vault tab: your projects first, then everything by kind, with a count on each tile
            - Logins for the same site sit together, and reused passwords are found correctly

            GitHub
            - Sign in with a token and import your repos, private ones included
            - Compare a set of Actions secrets and variables with GitHub, pull, push, and add the repo's environments

            And
            - Clearer keystore and API key pages: the key or certificate first, then copy and show
            """
        },
        release("0.0.0.1", "10 Dec 2026") {
            """
            - Recovery codes: keep a site's one-time codes with its account, copy one and tick it off once used
            - The Codes page shows how many are left, and warns at the last two
            - Cloud sync and Google sign-in
            """
        },
        release("0.0.0.0", "10 Dec 2026") {
            """
            - First beta of Akashic Vault
            - Two-factor codes laid out like an authenticator, over a grid of service logos
            - Logins, API keys, .env files, keystores and Firebase settings
            - Logos from 180 services, or upload your own
            - An optional account that keeps your vault in step across devices, encrypted with your master password
            """
        },
    )

    /** The versions to show: the coming changes first on the alpha, then every release. */
    fun shown(channel: AppChannel = AppInfo.channel): List<Release> =
        if (channel == AppChannel.Alpha && next.groups.isNotEmpty()) listOf(next) + releases else releases

    /** The newest release. */
    val latest: Release get() = releases.first()

    private fun release(version: String, date: String, text: () -> String) = Release(version, date, parse(text()))

    /** A part's name on its own line, its changes as "- " lines under it. */
    internal fun parse(text: String): List<ChangeGroup> {
        val groups = mutableListOf<ChangeGroup>()
        var title: String? = null
        var lines = mutableListOf<String>()
        fun flush() {
            if (lines.isNotEmpty()) groups += ChangeGroup(title, lines)
            title = null
            lines = mutableListOf()
        }
        text.trimIndent().lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            if (line.startsWith("- ")) lines += line.removePrefix("- ").trim()
            else { flush(); title = line }
        }
        flush()
        return groups
    }
}
