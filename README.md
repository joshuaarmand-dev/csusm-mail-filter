# CSUSM Mail Filter

![Java CI](https://github.com/joshuaarmand-dev/csusm-mail-filter/actions/workflows/maven.yml/badge.svg)

A desktop app that sorts your Gmail inbox into **Safe**, **Unfiltered** and **Unsafe**, and tells you *why* each email landed where it did.

It was built for students at Cal State San Marcos, whose inboxes mix Canvas and Teams notifications, real messages from professors, campus mass mailings, store promotions, and the occasional "PAID ASSISTANT POSITION $500 WEEKLY" from a Gmail account. Everything runs on your own computer: no server, and no email content leaves your machine.

![The Unsafe tab, showing a scam email and the reasons it was flagged](docs/screenshots/unsafe.png)

> Originally built for SE 370 at California State University San Marcos. See the [changelog](CHANGELOG.md) for what's new in each version.

---

## What it sorts your mail into

| Tab | Sub-tab | What goes there |
|---|---|---|
| **Safe** | General | Mail from `csusm.edu` or a domain you've allowed, **verified** by Gmail's sender checks (DMARC/DKIM) |
| | Canvas | Verified Canvas notifications: assignments, grades, announcements |
| | Teams | Verified Microsoft Teams notifications: mentions, chats, team posts |
| **Unfiltered** | | Personal or one-off mail with no warning signs, from a sender that isn't on a trusted list. A friend's Gmail, for example |
| **Unsafe** | Unsafe | Mail that matched a warning sign: phishing, spoofing, scams, risky links or attachments |
| | Spam & promotions | Automated bulk mail: store promotions, newsletters, and mass announcements, including the school's own |

Every message lands in exactly one place. When a message matches more than one rule, danger wins, so a verified CSUSM email with a phishing link is still Unsafe.

<table>
<tr>
<td><img src="docs/screenshots/safe-canvas.png" alt="Safe tab with the Canvas sub-tab selected"></td>
<td><img src="docs/screenshots/spam.png" alt="Unsafe tab with the Spam and promotions sub-tab selected"></td>
</tr>
<tr>
<td align="center">Safe / Canvas</td>
<td align="center">Unsafe / Spam &amp; promotions</td>
</tr>
</table>

---

## How a message is filed

Each email goes through these checks in order. The first one that applies decides where it goes.

```mermaid
flowchart TD
    A[New email] --> B{Any danger sign?<br/>spoofed sender, scam, phishing link,<br/>risky attachment, blocked domain}
    B -- yes --> U[Unsafe / Unsafe]
    B -- no --> C{Verified Canvas<br/>notification?}
    C -- yes --> SC[Safe / Canvas]
    C -- no --> D{Verified Teams<br/>notification?}
    D -- yes --> ST[Safe / Teams]
    D -- no --> E{Automated<br/>bulk mail?}
    E -- yes --> SP[Unsafe / Spam & promotions]
    E -- no --> F{Weak link signs only?<br/>URL shortener, odd domain ending}
    F -- yes --> U
    F -- no --> G{From CSUSM or an allowed<br/>domain, and verified?}
    G -- yes --> SG[Safe / General]
    G -- no --> UF[Unfiltered]
```

### Danger signs (Unsafe)

**Sender**
- Claims to be from `csusm.edu` (or an allowed domain) but **fails DMARC**, meaning the address was forged
- Display name pretends to be CSUSM, like `"CSUSM IT Service Desk" <helpdesk@gmail.com>`, or shows a different address than the real one
- Reply-To sends your answer somewhere else, such as a Gmail account. This catches the common "hacked campus account, reply to my Gmail" scam even when the sender is real.
- Sender domain imitates `csusm.edu` or an allowed domain: `cssum.com`, `csusm-login.com`, `csusrn.net`
- Sender is on your block list

**Scams.** The scam check adds up points:

| Sign | Points |
|---|---|
| Subject in ALL CAPS | 1 |
| Excessive punctuation (`!!!`, `$$`) | 1 |
| Too-good-to-be-true wording: fake jobs, prizes, gift cards, Zelle/Cash App, crypto, "kindly reply" | 2 |
| Promises a dollar amount (`$500`) | 1 |
| Sent from a personal account (Gmail, Outlook, Yahoo...) | 1 |
| No body text at all | 2 |

A message is flagged at **3 points**, but only if at least one sign is about the content itself. A friend's empty "lunch?" email from Gmail scores 3 but isn't a scam. Bulk mail needs **5 points**, so a real store giveaway stays in Spam.

**Links**
- Link text that shows one website but goes to another (`www.paypal.com` → `secure-login.top`)
- Lookalike domains, including Unicode tricks like a Cyrillic "а" in `аpple.com`
- Links to raw IP addresses, and login pages over unencrypted `http://`
- Link hosts on your block list
- Outlook SafeLinks wrappers are unwrapped first, so the real destination is what gets checked

**Attachments**
- Programs (`.exe`, `.js`, `.vbs`...), disguised names (`invoice.pdf.exe`), HTML and disk-image files, and macro-enabled Office files

### Bulk mail (Spam & promotions)

Mailing software leaves fingerprints that a person writing an email doesn't. One strong sign is enough:

- Gmail filed it under **Promotions**
- An unsubscribe or mailing-list header (`List-Unsubscribe`, `List-Id`)
- `Precedence: bulk`
- Headers from email marketing services (Mailchimp, SendGrid, Mailgun, Salesforce...)
- An automated sender address: `no-reply@`, `newsletter@`, `notifications@`...

Weak signs (an `info@` address, the word "unsubscribe" in the body) only count when there are two of them.

### Why "verified" matters

The From line of an email is just text, and anyone can type `it@csusm.edu`. Gmail checks whether a message really came from the domain it claims (DMARC and DKIM) and records the result in a header. This app only trusts results written by Gmail itself, and only files mail under Safe when that check passed.

---

## Using the app

- **Signing in.** You sign in each time you open the app, and you're signed out when you close it. To skip that on your own computer, tick **Keep me signed in on this computer** in the sign-in window. Leave it off on shared or lab computers.
- **Account menu.** The button at the top right shows who you're signed in as. **Sign out** ends the session, and **Forget me on this computer** deletes a kept sign-in so you'll be asked again next time. Both cancel the session with Google and clear the downloaded mail from the window.
- **Scan inbox** downloads your newest messages (25 to 1,000) and sorts them. Downloads go 50 at a time, so 100 messages take a few seconds. A second scan only downloads new mail.
- Click a message to see its **verdict** and every reason behind it.
- **Open in Gmail** (or double-click, or press Enter) opens the message in your browser.
- **Allow domain** trusts a sender's domain, **Block domain** always files it under Unsafe, and **Remove from lists** forgets it. The current results update instantly.
- **Search** (Ctrl/Cmd+F) filters by sender, subject or reason.
- **Export CSV** saves the scan for a spreadsheet. Values that could run as formulas in Excel are neutralized.
- **Dark mode** is one click away.

![Dark mode](docs/screenshots/dark.png)

---

## Setup

### Prerequisites

- Java 17 or newer
- Maven 3
- A Google account
- A Google Cloud project with the **Gmail API** enabled

### 1. Create Google credentials

1. In [Google Cloud Console](https://console.cloud.google.com/), enable the Gmail API for your project.
2. Under **APIs & Services → Credentials**, create an **OAuth client ID** of type **Desktop app**.
3. Download the JSON file and save it **outside the project**, in the app's folder in your home directory:

   ```bash
   mkdir -p ~/.csusm-filter
   mv ~/Downloads/client_secret_*.json ~/.csusm-filter/credentials.json
   chmod 600 ~/.csusm-filter/credentials.json
   ```

   Keeping it out of the project means it can't be committed to git or bundled into a jar or `.app` you share. To keep it somewhere else, set the `CSUSM_FILTER_CREDENTIALS` environment variable to its path. The app won't read credentials from `src/main/resources`; if you have an old copy there, move it.

### 2. Run it

```bash
mvn exec:java
```

Each time the app opens, it asks you to sign in. You finish on Google's page in your browser, where you pick your account. The app asks for **read-only** Gmail access: it can't send, delete or change anything.

### Or build a standalone app

```bash
mvn clean package
java -jar target/csusm-mail-filter.jar
```

### Where your data lives

| What | Where |
|---|---|
| Google OAuth client file | `~/.csusm-filter/credentials.json` (owner-only) |
| Your sign-in | In memory only, gone when you close the app. Saved to `~/.csusm-filter/saved-sign-in` (owner-only) only if you choose **Keep me signed in** |
| Allow and block lists | `~/.csusm-filter/companies.json` |

Older versions saved your sign-in automatically in `~/.csusm-filter/tokens`. This version deletes that folder the first time it starts, then asks you to sign in.

---

## Privacy and security

- You sign in through Google's own page, choosing your account each time. Your password never passes through the app.
- **Nothing is remembered unless you ask.** By default your sign-in exists only in memory. When you close the app or sign out, the app also asks Google to cancel the session, so a copied token stops working. A kept sign-in is saved only after you tick **Keep me signed in on this computer**, and **Forget me on this computer** deletes and cancels it.
- Gmail access is **read-only**: the app can't send, delete or change mail.
- All checks run on your computer. No email content is sent to any server, and downloaded messages are kept in memory only while the app is open.
- **No secrets in the code or the repository.** The OAuth client file (and a kept sign-in, if you choose one) live in `~/.csusm-filter`, outside the project, with owner-only permissions.
- **No secrets in builds.** Maven is set to leave `credentials.json`, `client_secret*.json`, keys and tokens out of `target/`, the jar and any packaged app, even if a copy is left in `src/main/resources`.
- **Secret scanning.** A GitHub Action ([gitleaks](https://github.com/gitleaks/gitleaks)) checks every push and pull request for passwords, API keys and private keys, and fails the check if it finds one. `.gitignore` also blocks common secret files.
- **Least-privilege CI.** Workflows run with a read-only GitHub token.
- The sign-in redirect is only accepted on `localhost`.
- Email content shown in the app is HTML-escaped, so a malicious subject can't inject markup, and CSV exports neutralize spreadsheet formulas.

If you think your client secret has leaked, open **Google Cloud Console → APIs & Services → Credentials**, add a new secret to your OAuth client, delete the old one, and download the new file to `~/.csusm-filter/credentials.json`.

---

## Running the tests

```bash
mvn test
```

There are 174 unit tests, and none of them need a Gmail account. They cover every detector, including the cases each one must *not* flag: other Cal State `.edu` domains, Canvas links on `csusm.instructure.com`, a friend's short Gmail message, a CS course email that mentions "cryptography". GitHub Actions runs them on every push and pull request.

---

## Project structure

```
src/main/java/edu/csusm/mailfilter/
├── ui/        CsusmMailUI (window), SignInDialog, TabStrip, MessageRowRenderer,
│              MessageDetails (verdict panel), Theme
├── service/   GmailService (sign-in, batched download, cache)
│              EmailAnalyzer (runs every check and files each message)
│              ClientSecretsLocator (finds credentials outside the project)
│              SavedSignIn ("Keep me signed in": save, forget, revoke)
│              SenderAuth, SenderChecks, ScamChecks, BulkMailDetector,
│              NotificationSources, LinkScanner, AttachmentChecks
├── model/     Msg, Category, Analysis, LinkScanResult
├── store/     CompaniesStore (allow and block lists)
└── util/      Domains (lookalike detection), EmailUtils, CsvExporter
```

**Tech:** Java 17, Swing with [FlatLaf](https://www.formdev.com/flatlaf/), Gmail API with OAuth 2.0, jsoup, Gson, JUnit 5, Maven, GitHub Actions.

---

## Background

CSUSM students get a lot of email from senders they don't know, and some of it is phishing. Gmail's spam filter catches a lot, but it rarely explains itself. This app was built to make those decisions visible.

The first version used Microsoft Graph and Outlook, but campus permissions blocked the access it needed. It was rebuilt on the Gmail API with the same goal.

---

## Limitations

- Detection is rule-based. It will miss some phishing and occasionally flag something legitimate. Check the reasons, and use Allow or Block to correct it.
- Legitimate sites with "csusm" in their name (such as `csusmcougars.com`) look like lookalikes until you allow them.
- Student clubs that email from Gmail with "CSUSM" in their name are flagged, because fake "CSUSM IT" emails look the same.
- Only the Gmail inbox is scanned.

## Roadmap

- [x] Split into UI, service, model and utility packages
- [x] Unit tests and GitHub Actions
- [x] Sender verification (DMARC/DKIM)
- [x] Risk explanation panel
- [x] CSV export
- [x] Batched, cached downloads
- [x] Canvas, Teams, Spam and scam detection
- [x] Redesigned interface with dark mode
- [ ] Apply Gmail labels for each category (needs a broader permission, opt-in)
- [ ] Check in the background and notify when unsafe mail arrives
- [ ] Let users tune the scam score

---

## Disclaimer

This is an educational tool that makes email risk easier to see. It is not a replacement for Gmail's built-in protection, and shouldn't be your only defense against phishing.
