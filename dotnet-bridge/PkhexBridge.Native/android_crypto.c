/*
 * Android ships no OpenSSL that apps may use, and .NET's linux-bionic libraries abort the process the first time
 * managed code hashes or encrypts. PKHeX does both for 3DS and Switch saves. This file replaces .NET's OpenSSL shim
 * with the few primitives PKHeX needs: MD5, SHA-1, SHA-256 and AES in ECB and CBC modes.
 * Anything else is reported as unavailable, which .NET turns into an ordinary exception.
 *
 * Save files are not secrets: the code is simple rather than hardened against timing attacks. Do not reuse it.
 */
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#define EXPORT __attribute__((visibility("hidden")))

static uint32_t rol(uint32_t v, int n) { return (v << n) | (v >> (32 - n)); }
static uint32_t ror(uint32_t v, int n) { return (v >> n) | (v << (32 - n)); }
static uint32_t be32(const uint8_t *p) { return (uint32_t)p[0] << 24 | (uint32_t)p[1] << 16 | (uint32_t)p[2] << 8 | p[3]; }
static uint32_t le32(const uint8_t *p) { return (uint32_t)p[3] << 24 | (uint32_t)p[2] << 16 | (uint32_t)p[1] << 8 | p[0]; }

/* ---- Hashes ---- */

typedef struct { int words; int bigEndian; uint32_t init[8]; void (*block)(uint32_t *, const uint8_t *); } Digest;
typedef struct { const Digest *type; uint32_t state[8]; uint64_t total; uint8_t buffer[64]; } DigestCtx;

static void md5Block(uint32_t *s, const uint8_t *p)
{
    static const uint8_t shifts[16] = { 7, 12, 17, 22, 5, 9, 14, 20, 4, 11, 16, 23, 6, 10, 15, 21 };
    static const uint32_t k[64] = {
        0xd76aa478, 0xe8c7b756, 0x242070db, 0xc1bdceee, 0xf57c0faf, 0x4787c62a, 0xa8304613, 0xfd469501,
        0x698098d8, 0x8b44f7af, 0xffff5bb1, 0x895cd7be, 0x6b901122, 0xfd987193, 0xa679438e, 0x49b40821,
        0xf61e2562, 0xc040b340, 0x265e5a51, 0xe9b6c7aa, 0xd62f105d, 0x02441453, 0xd8a1e681, 0xe7d3fbc8,
        0x21e1cde6, 0xc33707d6, 0xf4d50d87, 0x455a14ed, 0xa9e3e905, 0xfcefa3f8, 0x676f02d9, 0x8d2a4c8a,
        0xfffa3942, 0x8771f681, 0x6d9d6122, 0xfde5380c, 0xa4beea44, 0x4bdecfa9, 0xf6bb4b60, 0xbebfbc70,
        0x289b7ec6, 0xeaa127fa, 0xd4ef3085, 0x04881d05, 0xd9d4d039, 0xe6db99e5, 0x1fa27cf8, 0xc4ac5665,
        0xf4292244, 0x432aff97, 0xab9423a7, 0xfc93a039, 0x655b59c3, 0x8f0ccc92, 0xffeff47d, 0x85845dd1,
        0x6fa87e4f, 0xfe2ce6e0, 0xa3014314, 0x4e0811a1, 0xf7537e82, 0xbd3af235, 0x2ad7d2bb, 0xeb86d391 };
    uint32_t a = s[0], b = s[1], c = s[2], d = s[3];
    for (int i = 0; i < 64; i++) {
        uint32_t f; int g;
        if (i < 16) { f = (b & c) | (~b & d); g = i; }
        else if (i < 32) { f = (d & b) | (~d & c); g = (5 * i + 1) & 15; }
        else if (i < 48) { f = b ^ c ^ d; g = (3 * i + 5) & 15; }
        else { f = c ^ (b | ~d); g = (7 * i) & 15; }
        f += a + k[i] + le32(p + 4 * g);
        a = d; d = c; c = b; b += rol(f, shifts[(i / 16) * 4 + (i & 3)]);
    }
    s[0] += a; s[1] += b; s[2] += c; s[3] += d;
}

static void sha1Block(uint32_t *s, const uint8_t *p)
{
    uint32_t w[80];
    for (int i = 0; i < 16; i++) w[i] = be32(p + 4 * i);
    for (int i = 16; i < 80; i++) w[i] = rol(w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16], 1);
    uint32_t a = s[0], b = s[1], c = s[2], d = s[3], e = s[4];
    for (int i = 0; i < 80; i++) {
        uint32_t f, k;
        if (i < 20) { f = (b & c) | (~b & d); k = 0x5a827999; }
        else if (i < 40) { f = b ^ c ^ d; k = 0x6ed9eba1; }
        else if (i < 60) { f = (b & c) | (b & d) | (c & d); k = 0x8f1bbcdc; }
        else { f = b ^ c ^ d; k = 0xca62c1d6; }
        uint32_t t = rol(a, 5) + f + e + k + w[i];
        e = d; d = c; c = rol(b, 30); b = a; a = t;
    }
    s[0] += a; s[1] += b; s[2] += c; s[3] += d; s[4] += e;
}

static void sha256Block(uint32_t *s, const uint8_t *p)
{
    static const uint32_t k[64] = {
        0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
        0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
        0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
        0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2 };
    uint32_t w[64], v[8];
    for (int i = 0; i < 16; i++) w[i] = be32(p + 4 * i);
    for (int i = 16; i < 64; i++) {
        uint32_t x = w[i - 15], y = w[i - 2];
        w[i] = w[i - 16] + (ror(x, 7) ^ ror(x, 18) ^ (x >> 3)) + w[i - 7] + (ror(y, 17) ^ ror(y, 19) ^ (y >> 10));
    }
    memcpy(v, s, sizeof v);
    for (int i = 0; i < 64; i++) {
        uint32_t t1 = v[7] + (ror(v[4], 6) ^ ror(v[4], 11) ^ ror(v[4], 25)) + ((v[4] & v[5]) ^ (~v[4] & v[6])) + k[i] + w[i];
        uint32_t t2 = (ror(v[0], 2) ^ ror(v[0], 13) ^ ror(v[0], 22)) + ((v[0] & v[1]) ^ (v[0] & v[2]) ^ (v[1] & v[2]));
        memmove(v + 1, v, 7 * sizeof *v);
        v[4] += t1; v[0] = t1 + t2;
    }
    for (int i = 0; i < 8; i++) s[i] += v[i];
}

static const Digest Md5 = { 4, 0, { 0x67452301, 0xefcdab89, 0x98badcfe, 0x10325476 }, md5Block };
static const Digest Sha1 = { 5, 1, { 0x67452301, 0xefcdab89, 0x98badcfe, 0x10325476, 0xc3d2e1f0 }, sha1Block };
static const Digest Sha256 = { 8, 1, { 0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19 }, sha256Block };

static void digestInit(DigestCtx *c, const Digest *type)
{
    c->type = type;
    c->total = 0;
    memcpy(c->state, type->init, sizeof c->state);
}

static void digestUpdate(DigestCtx *c, const uint8_t *data, size_t size)
{
    size_t used = c->total & 63;
    c->total += size;
    if (used != 0) {
        size_t take = 64 - used < size ? 64 - used : size;
        memcpy(c->buffer + used, data, take);
        data += take; size -= take;
        if (used + take < 64) return;
        c->type->block(c->state, c->buffer);
    }
    for (; size >= 64; data += 64, size -= 64) c->type->block(c->state, data);
    if (size != 0) memcpy(c->buffer, data, size);
}

/* Takes the context by value: .NET also asks for the running hash and then carries on. */
static int digestFinal(DigestCtx c, uint8_t *out)
{
    static const uint8_t padding[64] = { 0x80 };
    uint64_t bits = c.total * 8;
    uint8_t length[8];
    for (int i = 0; i < 8; i++) length[i] = (uint8_t)(bits >> (c.type->bigEndian ? 56 - 8 * i : 8 * i));
    digestUpdate(&c, padding, 1 + ((119 - (c.total & 63)) & 63));
    digestUpdate(&c, length, 8);
    for (int i = 0; i < c.type->words * 4; i++)
        out[i] = (uint8_t)(c.state[i / 4] >> (c.type->bigEndian ? 24 - 8 * (i & 3) : 8 * (i & 3)));
    return c.type->words * 4;
}

EXPORT const void *CryptoNative_EvpMd5(void) { return &Md5; }
EXPORT const void *CryptoNative_EvpSha1(void) { return &Sha1; }
EXPORT const void *CryptoNative_EvpSha256(void) { return &Sha256; }
EXPORT const void *CryptoNative_EvpSha384(void) { return NULL; }
EXPORT const void *CryptoNative_EvpSha512(void) { return NULL; }
EXPORT const void *CryptoNative_EvpSha3_256(void) { return NULL; }
EXPORT const void *CryptoNative_EvpSha3_384(void) { return NULL; }
EXPORT const void *CryptoNative_EvpSha3_512(void) { return NULL; }
EXPORT const void *CryptoNative_EvpShake128(void) { return NULL; }
EXPORT const void *CryptoNative_EvpShake256(void) { return NULL; }
EXPORT int32_t CryptoNative_EvpMdSize(const Digest *type) { return type ? type->words * 4 : 0; }
EXPORT int32_t CryptoNative_GetMaxMdSize(void) { return 64; }

EXPORT int32_t CryptoNative_EvpDigestOneShot(const Digest *type, const void *source, int32_t size, uint8_t *md, uint32_t *mdSize)
{
    if (!type || size < 0 || !md || !mdSize) return 0;
    DigestCtx c;
    digestInit(&c, type);
    digestUpdate(&c, source, (size_t)size);
    *mdSize = (uint32_t)digestFinal(c, md);
    return 1;
}

EXPORT DigestCtx *CryptoNative_EvpMdCtxCreate(const Digest *type)
{
    DigestCtx *c = type ? malloc(sizeof *c) : NULL;
    if (c) digestInit(c, type);
    return c;
}

EXPORT void CryptoNative_EvpMdCtxDestroy(DigestCtx *c) { free(c); }

EXPORT int32_t CryptoNative_EvpDigestUpdate(DigestCtx *c, const void *data, int32_t size)
{
    if (!c || size < 0) return 0;
    digestUpdate(c, data, (size_t)size);
    return 1;
}

EXPORT int32_t CryptoNative_EvpDigestCurrent(const DigestCtx *c, uint8_t *md, uint32_t *size)
{
    if (!c || !md || !size) return 0;
    *size = (uint32_t)digestFinal(*c, md);
    return 1;
}

/* ---- AES ---- */

typedef struct { int keyBytes; int cbc; } Cipher;
typedef struct { uint8_t round[240]; int rounds; int cbc; int encrypt; int padding; uint8_t iv[16]; } CipherCtx;

static uint8_t sbox[256], inverse[256];

static uint8_t times2(uint8_t x) { return (uint8_t)(x << 1 ^ (x >> 7) * 0x1b); }

static uint8_t times(uint8_t x, int n)
{
    uint8_t r = 0;
    for (; n; n >>= 1, x = times2(x)) if (n & 1) r ^= x;
    return r;
}

__attribute__((constructor)) static void buildTables(void)
{
    uint8_t p = 1, q = 1;
    do {
        p = p ^ times2(p);
        q ^= q << 1; q ^= q << 2; q ^= q << 4;
        if (q & 0x80) q ^= 0x09;
        uint8_t x = q ^ (uint8_t)(q << 1 | q >> 7) ^ (uint8_t)(q << 2 | q >> 6) ^ (uint8_t)(q << 3 | q >> 5) ^ (uint8_t)(q << 4 | q >> 4);
        sbox[p] = x ^ 0x63;
    } while (p != 1);
    sbox[0] = 0x63;
    for (int i = 0; i < 256; i++) inverse[sbox[i]] = (uint8_t)i;
}

static void expandKey(CipherCtx *c, const uint8_t *key, int keyBytes)
{
    uint8_t rcon = 1;
    c->rounds = keyBytes / 4 + 6;
    memcpy(c->round, key, (size_t)keyBytes);
    for (int i = keyBytes; i < 16 * (c->rounds + 1); i += 4) {
        uint8_t t[4];
        memcpy(t, c->round + i - 4, 4);
        if (i % keyBytes == 0) {
            uint8_t first = t[0];
            t[0] = sbox[t[1]] ^ rcon; t[1] = sbox[t[2]]; t[2] = sbox[t[3]]; t[3] = sbox[first];
            rcon = times2(rcon);
        } else if (keyBytes == 32 && i % 32 == 16) {
            for (int j = 0; j < 4; j++) t[j] = sbox[t[j]];
        }
        for (int j = 0; j < 4; j++) c->round[i + j] = c->round[i + j - keyBytes] ^ t[j];
    }
}

static void addKey(uint8_t *s, const uint8_t *key) { for (int i = 0; i < 16; i++) s[i] ^= key[i]; }

static void encryptBlock(const CipherCtx *c, uint8_t *s)
{
    addKey(s, c->round);
    for (int r = 1; r <= c->rounds; r++) {
        uint8_t t[16];
        for (int i = 0; i < 16; i++) t[i] = sbox[s[(i + 4 * (i & 3)) & 15]];
        for (int i = 0; i < 16; i += 4) {
            uint8_t all = t[i] ^ t[i + 1] ^ t[i + 2] ^ t[i + 3];
            for (int j = 0; j < 4; j++)
                s[i + j] = r == c->rounds ? t[i + j] : t[i + j] ^ all ^ times2(t[i + j] ^ t[i + ((j + 1) & 3)]);
        }
        addKey(s, c->round + 16 * r);
    }
}

static void decryptBlock(const CipherCtx *c, uint8_t *s)
{
    for (int r = c->rounds; r > 0; r--) {
        uint8_t t[16];
        addKey(s, c->round + 16 * r);
        for (int i = 0; i < 16; i += 4)
            for (int j = 0; j < 4; j++)
                t[i + j] = r == c->rounds ? s[i + j]
                    : times(s[i + j], 14) ^ times(s[i + ((j + 1) & 3)], 11) ^ times(s[i + ((j + 2) & 3)], 13) ^ times(s[i + ((j + 3) & 3)], 9);
        for (int i = 0; i < 16; i++) s[(i + 4 * (i & 3)) & 15] = inverse[t[i]];
    }
    addKey(s, c->round);
}

#define AES(bits) \
    EXPORT const void *CryptoNative_EvpAes##bits##Ecb(void) { static const Cipher c = { bits / 8, 0 }; return &c; } \
    EXPORT const void *CryptoNative_EvpAes##bits##Cbc(void) { static const Cipher c = { bits / 8, 1 }; return &c; } \
    EXPORT const void *CryptoNative_EvpAes##bits##Cfb8(void) { return NULL; } \
    EXPORT const void *CryptoNative_EvpAes##bits##Cfb128(void) { return NULL; }
AES(128)
AES(192)
AES(256)

EXPORT CipherCtx *CryptoNative_EvpCipherCreate2(const Cipher *type, const uint8_t *key, int32_t keyBits, int32_t effectiveBits, const uint8_t *iv, int32_t encrypt)
{
    (void)effectiveBits;
    if (!type || !key || keyBits != type->keyBytes * 8 || (type->cbc && !iv)) return NULL;
    CipherCtx *c = calloc(1, sizeof *c);
    if (!c) return NULL;
    expandKey(c, key, type->keyBytes);
    c->cbc = type->cbc;
    c->encrypt = encrypt != 0;
    c->padding = 1;
    if (c->cbc) memcpy(c->iv, iv, 16);
    return c;
}

EXPORT void CryptoNative_EvpCipherDestroy(CipherCtx *c) { free(c); }

/* .NET pads by itself and always turns this off; other uses fail in Update. */
EXPORT int32_t CryptoNative_EvpCipherCtxSetPadding(CipherCtx *c, int32_t padding)
{
    if (!c) return 0;
    c->padding = padding;
    return 1;
}

EXPORT int32_t CryptoNative_EvpCipherUpdate(CipherCtx *c, uint8_t *out, int32_t *outSize, const uint8_t *in, int32_t size)
{
    if (!c || !outSize || size < 0 || size % 16 != 0 || c->padding != 0) return 0;
    for (int32_t at = 0; at < size; at += 16) {
        uint8_t block[16], source[16]; /* input and output may be the same buffer */
        memcpy(source, in + at, 16);
        memcpy(block, source, 16);
        if (c->encrypt) {
            if (c->cbc) addKey(block, c->iv);
            encryptBlock(c, block);
            if (c->cbc) memcpy(c->iv, block, 16);
        } else {
            decryptBlock(c, block);
            if (c->cbc) { addKey(block, c->iv); memcpy(c->iv, source, 16); }
        }
        memcpy(out + at, block, 16);
    }
    *outSize = size;
    return 1;
}

EXPORT int32_t CryptoNative_EvpCipherFinalEx(CipherCtx *c, uint8_t *out, int32_t *outSize)
{
    (void)out;
    if (!c || !outSize) return 0;
    *outSize = 0;
    return 1;
}

/* ---- Library plumbing ---- */

EXPORT int32_t CryptoNative_EnsureOpenSslInitialized(void) { return 0; }
EXPORT int64_t CryptoNative_OpenSslVersionNumber(void) { return 0x30000000L; }

EXPORT uint64_t CryptoNative_ErrGetExceptionError(int32_t *isAllocFailure)
{
    if (isAllocFailure) *isAllocFailure = 0;
    return 1;
}

EXPORT void CryptoNative_ErrErrorStringN(uint64_t error, char *buffer, int32_t size)
{
    static const char text[] = "Operation not available in SaveDex's Android crypto";
    (void)error;
    if (!buffer || size <= 0) return;
    size_t n = sizeof text <= (size_t)size ? sizeof text : (size_t)size;
    memcpy(buffer, text, n);
    buffer[n - 1] = 0;
}

#ifdef __BIONIC__
EXPORT int32_t CryptoNative_GetRandomBytes(uint8_t *buffer, int32_t size)
{
    if (size < 0) return 0;
    arc4random_buf(buffer, (size_t)size);
    return 1;
}
#endif
