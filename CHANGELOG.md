# Changelog

All notable changes to CSUSM Mail Filter. Versions follow [semantic versioning](https://semver.org/):
a major version for big changes to how the app works or looks, a minor version for smaller new features.

## 2.0.0: New tabs and redesigned interface

The biggest update so far. Mail is now sorted into three main tabs with sub-tabs, and the whole interface has been rebuilt.

### New tabs
- **Safe** with **General**, **Canvas** and **Teams** sub-tabs. Canvas and Teams notifications only count when Gmail verifies they really came from Instructure or Microsoft.
- **Unfiltered** for personal or one-off mail with no warning signs.
- **Unsafe** with **Unsafe** and **Spam & promotions** sub-tabs. Automated bulk mail (store promotions, newsletters, the school's mass announcements) now goes to Spam instead of mixing with real mail.

### New detection
- **Scam check** for "too good to be true" mail: ALL CAPS subjects, fake jobs, prizes, gift cards, money transfers, personal email accounts and empty bodies.
- **Bulk mail detection** from Gmail's Promotions label, unsubscribe and mailing-list headers, marketing-service headers and no-reply senders.
- **Lookalike domains** of csusm.edu or allowed domains (`cssum.com`, `csusm-login.com`), while other `.edu` schools and vendor sites like `csusm.instructure.com` are not flagged.
- Link text that shows one site but goes to another, raw IP links, and login pages over plain `http://`.
- Display names that impersonate CSUSM, and Reply-To addresses that redirect replies to a personal account.
- Dangerous attachments: programs, disguised names (`invoice.pdf.exe`), HTML/disk images and macro-enabled Office files.

### Redesigned interface
- Large main tabs and sub-tabs with live counts.
- Message list with sender, date, subject and a preview, or the top warning sign for risky mail.
- Details panel with a colored verdict and a plain-language explanation of every reason.
- Search (Ctrl/Cmd+F), keyboard shortcuts, and a dark mode.
- Modern look with FlatLaf.

### Faster
- Messages download 50 at a time and are cached, so 100 messages take seconds instead of about a minute, and a second scan only downloads new mail.
- Allow and Block update the results instantly.

### Project
- README rewritten with screenshots and a flowchart of how mail is sorted.
- 159 unit tests (up from 74). Dependabot keeps dependencies current.

## 1.0.0
- Filtered, Unfiltered and Unsafe tabs, sender verification (DMARC/DKIM), link checks, details panel, CSV export, unit tests and GitHub Actions.
