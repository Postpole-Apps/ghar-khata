# Play Store listing (draft)

This file is the Indian-English (en-IN) ads-era draft. Global default listing: docs/play-listing-en-US.md. Hindi listing: docs/play-listing-hi-IN.md.

## Title (29 chars, limit 30)
Ghar Khata - Milk & Maid Bill

## Short description (77 chars, limit 80)
Mark milk, maid & newspaper days. Share the monthly bill in English or Hindi.

## Category
House & Home (not Finance)

## Full description (2870 chars, limit 4000)

Ghar Khata is a simple home diary for everyone who comes to your door: the doodh wala, your kaamwali bai, the newspaper boy and the water can man. Mark the days, and the monthly bill adds itself up.

DOODH HISAB WITHOUT THE NOTEBOOK
Everything is "present" by default. Tap only the days something changed: no milk today, half a litre extra, a double delivery. Your milk diary keeps the litres and the rate, and the monthly bill is ready on the 1st.

MAID ATTENDANCE AND KAAMWALI BAI SALARY
Set a monthly salary and paid leaves. Ghar Khata counts absences and works out the salary for the month. Change the salary later and old months keep their old amount.

NEWSPAPER BILL, WATER CAN AND MORE
Newspaper copies per day, water can deliveries, cook or driver visits: pick per unit, per visit or monthly.

FASTER EVERY DAY
- Home-screen widget (free): see today's list, mark what changed, or tap "All as usual" to mark every unmarked provider in one go.
- "Mark all as usual" is also on the Today screen, with Undo.
- Away for a week? Mark a whole range of days off or absent at once, instead of tapping each day.

SHARE THE MONTHLY BILL, IN ENGLISH OR HINDI
Send the bill as text on WhatsApp and choose English or Hindi for the message, whatever language your app is in. Share all of a month's bills together in one message from the Providers screen. Pro adds bill images and PDFs, including one image or PDF with every provider's bill.

PERSONAL TOUCH (PRO)
Add your own greeting (for example "Namaste Raju ji") and a footer to the bills you share.

YEAR SUMMARY (PRO)
See each provider's year at a glance: billed, paid and still due, month by month, and share it as text.

YOUR LANGUAGE
Ghar Khata is available in English and Hindi. It follows your phone's language by default, and you can change it any time in Settings > Language.

PRIVATE AND SIMPLE
Your data is stored on your device. No account, no sign-up. The free version shows ads; you can remove them with a one-time purchase. Ad and data practices are described in the Privacy Policy; in regions that require it (such as the EEA, UK and Switzerland), ad choices are also available under Settings > Privacy options. Back up your data to a file you choose, and restore it any time. Restored the wrong file? Undo the restore from Settings within 24 hours. Backup is always free. Usage analytics and crash reports (not your diary entries) are described in the Privacy Policy.

FREE
Marking days, rates, paid leaves, the monthly bill and backup are free for up to 3 providers.

PRO (ONE-TIME PURCHASE, NO SUBSCRIPTION)
Unlimited providers, bill as image or PDF, all bills as one image or PDF, your own greeting and footer on bills, CSV export, year summary, a daily "mark today" reminder. Pro also removes ads.

REMOVE ADS (ONE-TIME PURCHASE)
Just want the ads gone? Remove ads hides them. Pro features stay locked.

Internal note, never pasted into Play. Search keywords: doodh hisab, milk diary, maid attendance, kaamwali bai salary, newspaper bill, water can, monthly bill.

## What's new draft (368 chars, limit 500)

- Choose English or Hindi in Settings > Language, and for each bill you share
- "All as usual" button on the home-screen widget
- Mark a range of days off in one go
- Year summary for each provider (Pro)
- Share all bills of a month together, as text, image or PDF
- Add your own greeting and footer to bills (Pro)
- Undo a backup restore from Settings within 24 hours

## Screenshot captions (suggestions for the owner to apply in Play Console; no assets changed)

EN:
1. Tap only the days that changed. The rest is "present".
2. One tap on the widget: "All as usual".
3. The monthly bill, shared on WhatsApp in English or Hindi.
4. Your year at a glance: billed, paid and still due.

HI:
1. सिर्फ़ वही दिन दबाएँ जिनमें कुछ बदला। बाकी सब "हाज़िर"।
2. विजेट पर एक टैप: "सब रोज़ जैसा"।
3. महीने का बिल, WhatsApp पर हिंदी या अंग्रेज़ी में।
4. पूरा साल एक नज़र में: बिल, दिया हुआ और बाकी।

## Wording rules
Avoid in the listing: "expense tracker", "budget", "loan", "udhaar/credit", "payments".

## Financial features declaration
Answer: **"My app doesn't provide any financial features."**
"Mark paid" is only a personal note; no money moves through the app. There is no UPI or payment integration.

## Other
- Privacy policy URL and support email are set in `app/src/main/res/values/app_config.xml`.
- Contains ads: the ads-shipping build shows ads (Google Mobile Ads, UMP consent). Declare in Play Console at release time (not done by this change).
- Permissions: INTERNET and AD_ID (analytics and ads), POST_NOTIFICATIONS (optional Pro reminder). No SMS, contacts, location, storage or exact-alarm permissions.
