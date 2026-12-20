# CryptMessage v1

## Wire format

The four ASCII bytes `CM1:` precede canonical, unpadded Base64URL of the
following fields in order. Integers use big-endian order.

| Field | Size |
|---|---|
| Random sender session ID | 16 bytes |
| Sequence, starting at 1 and stopping at 2^63 − 1 | 8 bytes |
| Encrypted UTF-8 text | 1–149 bytes |
| ChaCha20-Poly1305 tag | 16 bytes |

Associated data is the literal prefix followed by the 24 binary header bytes.
The nonce is four zero bytes followed by the sequence. The JDK HKDF-SHA256
input key material is the shared 32-byte random key, salt is the session ID,
info is ASCII `Borasisi-Pabu/CryptMessage/CM1`, and output is 32 bytes.
Each fresh send session uses SecureRandom. Sequence allocation is serialized,
consumed before encryption and never rolled back. A frame occupies
4 + ceil(4 × (40 + UTF-8 byte count) / 3) characters. The maximum is 256
and a lower configured send limit is enforced before transmission.

Up to four local profiles may be unlocked. Profile names stay local. All
unlocked keys are eligible for reception. Only the selected one sends.
The first authenticating key determines the replay state. Duplicate keys
are refused. Each key tracks 128 authenticated sessions with a sliding
64-sequence window per session. Sessions expire after 30 minutes without
an accepted message. The least recently accepted session is evicted at
capacity. Lock, disconnect, disable and restart discard volatile data.
Old frames can be accepted again after eviction or loss of state.

Uses the JDK [HKDF API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/javax/crypto/spec/HKDFParameterSpec.html)
and [ChaCha20-Poly1305](https://www.rfc-editor.org/rfc/rfc8439.html).

Password profiles use the external Bouncy Castle Argon2id implementation
(version 1.3, 65536 KiB, 3 passes, parallelism 4, 32-byte output, UTF-8
password). Share the random 16-byte public salt as `CMS1:` plus unpadded
Base64URL. No parameters come from the network. Derivation runs once per
unlock on a worker. Raw key transfer uses `CMK1:` plus unpadded Base64URL
of 32 random bytes. Use a secure channel outside the game for key exchange.

## Using the module

1. In a world, enable **Borasisi-Pabu → Crypt Message**. Choose a local profile
   name with 1 to 24 ASCII letters, digits, underscores or hyphens.
2. Choose **Create + copy key**. Transfer the CMK1 value privately outside
   Minecraft. Save it in a password manager if you need to reconnect. The
   other player pastes it into the masked field and clicks **Import key**.
   The module attempts to clear its unchanged clipboard copy after 30
   seconds of active play or when locked. Clipboard managers can retain it.
3. Alternatively, click **New salt + copy**. Share this public CMS1 string
   with recipients and agree on a strong password separately. Each person
   enters the same salt in the public salt box and the password in the
   masked field, then clicks **Unlock password**. A wrong password creates
   a different key and cannot be detected until a message is received.
4. Set Profile to the name to use for sending. Prefix mode encrypts
   `!crypt hello` as `hello`. Other chat is sent normally. Automatic
   covers typed public messages in the vanilla chat screen. DecryptOnly
   leaves all outgoing messages alone. Commands, including private messages,
   Meteor and Baritone commands, are outside this protection. Avoid prefix
   conflicts. Disable Better Chat to send encrypted messages.
5. The chat box shows the encoded length. A missing profile, invalid key,
   oversized message or encryption error blocks the selected submission.
   The client does not split or retry messages. Use **Lock + remove** or
   **Lock all** when done. Disable and disconnect also remove keys.

## Limits

The client reads only unfiltered player message bodies on the vanilla
display path. Chat plugins which convert them to system messages are
unsupported. Authenticated messages appear in a separate HUD for 15
seconds (four entries). Collapse Ciphertext replaces the displayed frame
with a marker after successful authentication. Unknown and duplicate
frames stay in their original form. The server, signed chat reports and
local chat logs can retain ciphertext.

The module skips vanilla history and drafts for selected submissions.
Plaintext remains visible during typing and on the HUD. Other mods,
narration, screenshots, clipboard history or a compromised client can expose
it. Java strings cannot be reliably erased. Other input screens, automated
sends and messages typed while disabled are outside this feature.

Anyone with the shared secret can create messages. The displayed name
comes from Minecraft. CM1 provides no individual sender authentication or
forward secrecy and does not hide metadata such as identity, timing or
length. Rotate the secret when someone leaves the group. No independent
security audit or live signed-chat compatibility test has been performed.
