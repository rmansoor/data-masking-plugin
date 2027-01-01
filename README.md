# data-masking-plugin: Data Masking step for PDI

A **Data Masking** step (Transform category) that masks personal and sensitive data inside Pentaho Data
Integration transformations, for GDPR, HIPAA and PCI DSS work: test-data provisioning, sharing extracts with
partners or offshore teams, and analytics on pseudonymized data. Pure Java, no third-party dependencies.

## Install

```bash
mvn package
unzip target/data-masking-plugin-*.zip -d <pdi>/data-integration/plugins/
```

Tested with PDI CE 10.1; compiles against PDI 9.4-based builds (Java 11).

## Methods

Each rule names a field, a method, its options and an optional output field (empty replaces the field in place).
Rules run in order; nulls stay null.

| Method | Example | Options | Output type |
|---|---|---|---|
| `partial` | `4111-1111-1111-1234` → `****-****-****-1234` | keep first (0), keep last (4), mask character (`*`). Separators are kept; a value too short to mask is masked completely | String |
| `email` | `j.smith@example.com` → `j******@example.com` | mask character; setting = keep domain `Y`/`N` | String |
| `hash` | `customer42` → `81cf1a05a96c4062…` | setting = output length (64) | String |
| `pseudonym` | `AB-1234` → `QF-8071` | none; digits stay digits, letters stay letters | String |
| `redact` | any → `****` | setting = replacement text | String |
| `nullify` | any → null | none | unchanged |
| `generalize_date` | `1984-07-23` → `1984-01-01` | setting = `YEAR`, `MONTH` or `DAY` | unchanged |
| `bucket_number` | `37` → `35` | setting = bucket size (required) | unchanged |

**Hash and pseudonym** use HMAC-SHA256 with the step's **secret key**: the same value and key always give the same
result, so masked identifiers still join across tables, files and runs, but they cannot be reversed or guessed
without the key. Use one key everywhere masked values must match, and pass it as a variable (for example
`${MASKING_KEY}` from a parameter or `kettle.properties`); a literal key is stored with PDI's password encoding,
which is obfuscation, not encryption. A run with a hash or pseudonym rule and no key is refused.

Pseudonyms are one-way and keep the format; they are not format-preserving *encryption* (not reversible), and two
different inputs can rarely map to the same pseudonym.

Metadata injection is supported for the key and the rules table.

## Sample

`samples/mask-customers-for-test-environment.ktr` reads the customer file from the
[parquet-plugin](../parquet-plugin) samples (so it needs that plugin too), masks name, e-mail, customer id and
sign-up date, and writes `samples/output/customers_masked.csv`:

```bash
./pan.sh -file=<repo>/samples/mask-customers-for-test-environment.ktr -param:MASKING_KEY=<secret>
```

## Build

```bash
mvn package   # tests + target/data-masking-plugin-<version>.zip
```

## Plugin package (.hpk)

CI also builds `data-masking-plugin-<version>.hpk`, the package the Helix Plugin Manager installs (`pdi-plugins install`, Tray,
the Helix server). Its manifest is [helix-plugin.json](helix-plugin.json); the build writes the version into it. The
`kettle-lines` job checks that the plugin compiles to the same classes against every Kettle line the manifest names
(9.4, 10.1, 11.1), so one package serves them all. The package is kept with the build artifacts only; it is not
published or signed yet.

<!-- CWDI-608 probe: docs-only change, do not merge -->
