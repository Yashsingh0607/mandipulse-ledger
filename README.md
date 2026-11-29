# MandiPulse Ledger

A voice-first deal log for mandi vendors, wholesale traders and small shopkeepers in India.
The vendor says a deal in Hinglish (with Wispr Flow dictation or a keyboard). The app:

1. picks out items, quantities, rates, discounts and earlier balances,
2. keeps every correction visible (old value struck through, new value shown),
3. asks a question instead of guessing when "adjust kar dena" has no direction,
4. calculates the total with exact `BigDecimal` code (never AI, never floating point),
5. reads the deal back aloud and as text,
6. lets buyer and seller confirm the **same version**; any edit makes a new version and cancels earlier confirmations; different amounts make the deal **Disputed** with no verdict,
7. creates a bilingual (Hindi + English) receipt with print and WhatsApp text sharing.

> Yeh record sirf yaad ke liye hai, kanooni saboot nahi. Payment nahi hota.
> It is a record aid, not legal proof, and it handles no payments.

## Run it (one command)

```bash
docker compose up --build
```

Open <http://localhost:3000>. No `.env` file and no secret keys are needed. (`.env.example` only lists `PORT`.)

Without Docker (needs Java 21 and Maven):

```bash
mvn spring-boot:run      # http://localhost:3000
mvn test                 # unit tests
```

## Try it in 60 seconds

Tap a preset, then **Samjho**, then **Theek hai**.

| Preset | Says | Expected |
|---|---|---|
| A | `40 kilo pyaaz 28 rupaye kilo ke bhaav se... nahi, 26.50 final... pichle 300 adjust kar dena.` | 28 struck through, rate 26.50, goods 1,060. The app asks which way the 300 goes. After "Buyer ko dena baaki hai": **1,360.00** |
| B | `dedh kilo tamatar 40 rupaye kilo, 5 rupaye discount.` | 1.5 x 40 - 5 = **55.00** |
| C | `10 kilo aloo 20 rupaye kilo, 5 kilo lahsun 120 rupaye kilo, pichla 200 baaki hai.` | 200 + 600 + 200 = **1,000.00** |

Then: confirm as Buyer and Seller (status Confirmed) -> **Edit karo** -> change the rate -> **Theek hai** (Version 2, confirmations cleared) -> enter a different amount under **Mismatch** (Disputed) -> **Receipt banao**.

## How voice works (honestly)

Wispr Flow is a dictation tool: it types into the "Deal bolo" box. This app does **not** record audio and does **not** call any Wispr Flow API. If dictation fails or mishears a number, every extracted value is editable before any total is calculated, and there are three one-tap presets plus manual entry. Read-back uses the browser's speech synthesis (hi-IN, falling back to en-IN) and always shows the same text on screen.

## Structure

```
src/main/java/com/mandipulse/core   plain Java, no framework: DealParser, Calculator, DealStore, Readback
src/main/java/com/mandipulse/api    Spring Boot: DealController, ApiErrors, AppConfig
src/main/resources/static           index.html, style.css, app.js (screen), receipt.js (receipt only)
src/test/java                       parser, calculator and version/confirmation tests
```

Parsing, calculation, versions and receipts are separate classes and files.

### API

| Method | Path | Does |
|---|---|---|
| POST | `/api/parse` | `{text}` -> structured deal (no totals) |
| POST | `/api/calculate` | deal -> exact totals, or 400 with what to fix |
| POST | `/api/deals` | "Theek hai": creates Version 1 |
| POST | `/api/deals/{id}/versions` | an edit: creates the next version |
| POST | `/api/deals/{id}/confirm` | `{role, version}` |
| POST | `/api/deals/{id}/mismatch` | `{role, version, expectedAmount}` |
| GET | `/api/deals/{id}` | deal with all versions |

### Rules the code enforces

- `payable = sum(quantity x final rate) - discount + amounts the buyer still owes - amounts the buyer already paid`, `BigDecimal`, scale 2, `HALF_UP`.
- A balance with no clear direction stays `UNSET` and **blocks the total**. "baaki / udhaar" = buyer owes; "de diya / mil gaya / mila" = buyer paid; "jama" alone and "adjust" alone are treated as unclear.
- Quantity, rate and name must be present and greater than zero. Discount cannot exceed goods.
- A correction after a rate updates the rate; with a unit ("nahi, 30 kilo") it updates the quantity; with several items and no item named it applies to the last item and is marked amber for review. A correction with nothing to correct is reported as a warning, never dropped silently.
- Confirmations and mismatches belong to one version. Confirming an old version returns 409.
- Handles `26.5`, `26,50`, `₹26.50`, `1,060`, Devanagari digits, `40kg`, `dedh`, `dhai`, `aadha`, `sawa`, `paune`, `saade`, `sau`, `hazaar`, grams (converted to kilo and flagged).

## Known limits

- **Hinglish in Roman script only.** Devanagari digits work; Devanagari words are not parsed.
- Parsing is rule-based, so unusual phrasing may be missed. It then shows a warning and the vendor edits the fields. There is no LLM in this version.
- Deals are kept **in memory** and are lost when the app restarts (no database yet).
- Buyer / Seller buttons are roles, **not identity checks**. Anyone on the device can press either.
- Not legal proof. No payments, UPI, accounts or login.
- Number words like "do" or "teen" are only read as numbers next to a unit or "sau/hazaar".
- Gram quantities are converted to kilo and flagged for a check.
- The receipt "Print" uses the browser print dialog (choose "Save as PDF" there).

## Testing status

- Core logic (parser, calculator, version store): 57 checks run and passing, including presets A, B and C, number formats, colloquial numbers, corrections, rounding, version and dispute rules.
- Browser flow against the same core classes: 42 checks passing (all three presets, struck-through corrections, blocked total, version 2, disputed deal, receipt, manual entry, no horizontal scroll at 420 px).
- The 24 JUnit tests in `src/test` pass when run through a small stand-in test runner (the real JUnit 5 jars could not be downloaded in the build sandbox).
- The Spring Boot layer (`DealController`, `ApiErrors`, `AppConfig`) type-checks against stand-ins for the Spring annotations, but has **not** been run on real Spring Boot, and the Docker image has **not** been built. Before submitting, run `mvn test` and `docker compose up --build`, open <http://localhost:3000>, and try preset A.
