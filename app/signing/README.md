# DesirePath test signing key

`desirepath-debug-test.p12` is a **test-only** debug signing key for local and CI debug APKs.

- It is **not** a production or store-distribution key.
- The password `desirepath-test-only` is public on purpose so every debug build uses the same certificate.
- Do not use this key to publish a release APK.
- `.gitignore` still ignores `*.jks` and `*.keystore`. This PKCS#12 file is tracked so CI and local builds share one signature.
