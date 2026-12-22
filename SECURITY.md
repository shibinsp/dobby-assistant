# Security

Dobby can hear the microphone and, if allowed, read notifications. Please report security problems privately with **Security → Report a vulnerability** on this repository, not in a public issue. Do not include real personal data.

## What to know
- Dobby has not had an independent security review.
- Chats, facts, documents and recordings are in the app's private storage and are not encrypted by Dobby. Exported ZIP files are not encrypted.
- `build.sh` signs with a local development key that uses a well-known password. Use your own release key before distributing the app.
- The Mac helper listens on this computer only and uses a shared key sent to the phone over USB.
