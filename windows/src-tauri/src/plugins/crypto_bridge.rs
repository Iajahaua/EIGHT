use aes::cipher::{
    block_padding::Pkcs7, generic_array::GenericArray, BlockDecrypt, BlockDecryptMut, BlockEncrypt,
    BlockEncryptMut, KeyInit, KeyIvInit,
};
use base64::{engine::general_purpose::STANDARD as B64, Engine as _};
use hmac::{Hmac, Mac};
use md5::Md5;
use pbkdf2::pbkdf2_hmac;
use sha1::Sha1;
use sha2::{Digest, Sha256, Sha384, Sha512};

type Aes128CbcDec = cbc::Decryptor<aes::Aes128>;
type Aes192CbcDec = cbc::Decryptor<aes::Aes192>;
type Aes256CbcDec = cbc::Decryptor<aes::Aes256>;
type Aes128CbcEnc = cbc::Encryptor<aes::Aes128>;
type Aes192CbcEnc = cbc::Encryptor<aes::Aes192>;
type Aes256CbcEnc = cbc::Encryptor<aes::Aes256>;

pub fn hash_hex(algo: &str, input: &str) -> String {
    let input_bytes = decode_tagged_bytes(input);
    match algo.to_lowercase().replace('-', "").as_str() {
        "md5" => hex::encode(Md5::digest(&input_bytes)),
        "sha1" => hex::encode(Sha1::digest(&input_bytes)),
        "sha384" => hex::encode(Sha384::digest(&input_bytes)),
        "sha512" => hex::encode(Sha512::digest(&input_bytes)),
        _ => hex::encode(Sha256::digest(&input_bytes)),
    }
}

pub fn hmac_hex(algo: &str, key: &str, msg: &str) -> Result<String, String> {
    let key_bytes = decode_tagged_bytes(key);
    let msg_bytes = decode_tagged_bytes(msg);
    match algo.to_lowercase().replace('-', "").as_str() {
        "md5" => {
            let mut mac = <Hmac<Md5> as Mac>::new_from_slice(&key_bytes).map_err(|e| e.to_string())?;
            mac.update(&msg_bytes);
            Ok(hex::encode(mac.finalize().into_bytes()))
        }
        "sha1" => {
            let mut mac = <Hmac<Sha1> as Mac>::new_from_slice(&key_bytes).map_err(|e| e.to_string())?;
            mac.update(&msg_bytes);
            Ok(hex::encode(mac.finalize().into_bytes()))
        }
        "sha384" => {
            let mut mac = <Hmac<Sha384> as Mac>::new_from_slice(&key_bytes).map_err(|e| e.to_string())?;
            mac.update(&msg_bytes);
            Ok(hex::encode(mac.finalize().into_bytes()))
        }
        "sha512" => {
            let mut mac = <Hmac<Sha512> as Mac>::new_from_slice(&key_bytes).map_err(|e| e.to_string())?;
            mac.update(&msg_bytes);
            Ok(hex::encode(mac.finalize().into_bytes()))
        }
        _ => {
            let mut mac = <Hmac<Sha256> as Mac>::new_from_slice(&key_bytes).map_err(|e| e.to_string())?;
            mac.update(&msg_bytes);
            Ok(hex::encode(mac.finalize().into_bytes()))
        }
    }
}

pub const MAX_PBKDF2_ITERATIONS: u32 = 600_000;
/// Upper bound for plugin random byte generation. Note: `runtime::__bynge_random_hex`
/// enforces an even stricter cap of 256 bytes (<= MAX_RANDOM_BYTES).
pub const MAX_RANDOM_BYTES: usize = 4096;

pub fn pbkdf2_hex(password: &str, salt: &str, iterations: u32, key_bytes: usize, algo: &str) -> String {
    let pw = decode_tagged_bytes(password);
    let st = decode_tagged_bytes(salt);
    let len = key_bytes.clamp(4, 128);
    let iters = iterations.clamp(1, MAX_PBKDF2_ITERATIONS);
    let mut out = vec![0u8; len];
    match algo.to_lowercase().replace('-', "").as_str() {
        "sha1" => pbkdf2_hmac::<Sha1>(&pw, &st, iters, &mut out),
        "sha384" => pbkdf2_hmac::<Sha384>(&pw, &st, iters, &mut out),
        "sha512" => pbkdf2_hmac::<Sha512>(&pw, &st, iters, &mut out),
        _ => pbkdf2_hmac::<Sha256>(&pw, &st, iters, &mut out),
    }
    hex::encode(out)
}

fn decode_tagged_bytes(raw: &str) -> Vec<u8> {
    if let Some(hex_str) = raw.strip_prefix("__hex__:") {
        if let Ok(bytes) = hex::decode(hex_str.trim()) {
            return bytes;
        }
    }
    if let Some(b64_str) = raw.strip_prefix("__b64__:") {
        if let Ok(bytes) = B64.decode(b64_str.trim()) {
            return bytes;
        }
    }
    if let Some(utf8_str) = raw.strip_prefix("__utf8__:") {
        return utf8_str.as_bytes().to_vec();
    }
    raw.as_bytes().to_vec()
}

fn decode_key_or_iv(raw: &str, is_key: bool) -> Result<Vec<u8>, String> {
    let is_tagged = raw.starts_with("__hex__:")
        || raw.starts_with("__b64__:")
        || raw.starts_with("__utf8__:");
    if let Some(hex_str) = raw.strip_prefix("__hex__:") {
        return hex::decode(hex_str.trim()).map_err(|e| format!("Invalid hex bytes: {e}"));
    }
    if let Some(b64_str) = raw.strip_prefix("__b64__:") {
        return B64.decode(b64_str.trim()).map_err(|e| format!("Invalid base64 bytes: {e}"));
    }
    if let Some(utf8_str) = raw.strip_prefix("__utf8__:") {
        return Ok(utf8_str.as_bytes().to_vec());
    }
    if !is_tagged && raw.chars().all(|c| c.is_ascii_hexdigit()) {
        let valid_hex_len = if is_key {
            matches!(raw.len(), 32 | 48 | 64)
        } else {
            raw.len() == 32
        };
        if valid_hex_len {
            if let Ok(b) = hex::decode(raw) {
                return Ok(b);
            }
        }
    }
    Ok(raw.as_bytes().to_vec())
}

fn validate_aes_key(key: &[u8]) -> Result<(), String> {
    match key.len() {
        16 | 24 | 32 => Ok(()),
        other => Err(format!("Invalid AES key length: {other} bytes (expected 16, 24, or 32)")),
    }
}

fn validate_cbc_iv(iv: &[u8]) -> Result<[u8; 16], String> {
    iv.try_into()
        .map_err(|_| format!("Invalid AES IV length: {} bytes (expected 16)", iv.len()))
}

fn pkcs7_pad(data: &[u8]) -> Vec<u8> {
    let pad = 16 - (data.len() % 16);
    let mut out = Vec::with_capacity(data.len() + pad);
    out.extend_from_slice(data);
    out.resize(data.len() + pad, pad as u8);
    out
}

fn pkcs7_unpad(buf: &[u8]) -> Result<&[u8], String> {
    if buf.is_empty() || buf.len() % 16 != 0 {
        return Err("Invalid PKCS7 padded block length".into());
    }
    let pad = *buf.last().unwrap() as usize;
    if pad == 0 || pad > 16 || pad > buf.len() {
        return Err("Invalid PKCS7 padding byte".into());
    }
    if !buf[buf.len() - pad..].iter().all(|&b| b as usize == pad) {
        return Err("Corrupt PKCS7 padding".into());
    }
    Ok(&buf[..buf.len() - pad])
}

fn aes_ecb_encrypt_blocks(key: &[u8], buf: &mut [u8]) -> Result<(), String> {
    if buf.len() % 16 != 0 {
        return Err("AES NoPadding plaintext length must be a multiple of 16 bytes".into());
    }
    match key.len() {
        16 => {
            let cipher = aes::Aes128::new_from_slice(key).map_err(|e| e.to_string())?;
            for chunk in buf.chunks_exact_mut(16) {
                cipher.encrypt_block(GenericArray::from_mut_slice(chunk));
            }
        }
        24 => {
            let cipher = aes::Aes192::new_from_slice(key).map_err(|e| e.to_string())?;
            for chunk in buf.chunks_exact_mut(16) {
                cipher.encrypt_block(GenericArray::from_mut_slice(chunk));
            }
        }
        32 => {
            let cipher = aes::Aes256::new_from_slice(key).map_err(|e| e.to_string())?;
            for chunk in buf.chunks_exact_mut(16) {
                cipher.encrypt_block(GenericArray::from_mut_slice(chunk));
            }
        }
        other => return Err(format!("Invalid AES key length: {other} bytes")),
    }
    Ok(())
}

fn aes_ecb_decrypt_blocks(key: &[u8], buf: &mut [u8]) -> Result<(), String> {
    if buf.len() % 16 != 0 {
        return Err("AES ciphertext length must be a multiple of 16 bytes".into());
    }
    match key.len() {
        16 => {
            let cipher = aes::Aes128::new_from_slice(key).map_err(|e| e.to_string())?;
            for chunk in buf.chunks_exact_mut(16) {
                cipher.decrypt_block(GenericArray::from_mut_slice(chunk));
            }
        }
        24 => {
            let cipher = aes::Aes192::new_from_slice(key).map_err(|e| e.to_string())?;
            for chunk in buf.chunks_exact_mut(16) {
                cipher.decrypt_block(GenericArray::from_mut_slice(chunk));
            }
        }
        32 => {
            let cipher = aes::Aes256::new_from_slice(key).map_err(|e| e.to_string())?;
            for chunk in buf.chunks_exact_mut(16) {
                cipher.decrypt_block(GenericArray::from_mut_slice(chunk));
            }
        }
        other => return Err(format!("Invalid AES key length: {other} bytes")),
    }
    Ok(())
}

/// OpenSSL EVP_BytesToKey KDF (MD5, matching CryptoJS.kdf.OpenSSL) -> (32-byte key, 16-byte iv).
fn evp_bytes_to_key_aes256(passphrase: &[u8], salt: &[u8]) -> ([u8; 32], [u8; 16]) {
    let mut derived = Vec::with_capacity(48);
    let mut prev: Vec<u8> = Vec::new();
    while derived.len() < 48 {
        let mut hasher = Md5::new();
        if !prev.is_empty() {
            hasher.update(&prev);
        }
        hasher.update(passphrase);
        hasher.update(salt);
        prev = hasher.finalize().to_vec();
        derived.extend_from_slice(&prev);
    }
    let mut key = [0u8; 32];
    let mut iv = [0u8; 16];
    key.copy_from_slice(&derived[0..32]);
    iv.copy_from_slice(&derived[32..48]);
    (key, iv)
}

pub fn aes_decrypt_with_mode(
    cipher_b64: &str,
    key_raw: &str,
    iv_raw: &str,
    mode: &str,
    padding: &str,
) -> Result<String, String> {
    let mut raw_bytes = B64.decode(cipher_b64.trim()).map_err(|e| e.to_string())?;
    let key = decode_key_or_iv(key_raw, true)?;
    let iv = decode_key_or_iv(iv_raw, false)?;
    let is_ecb = mode.trim().eq_ignore_ascii_case("ecb");
    let no_pad = padding.trim().eq_ignore_ascii_case("nopadding")
        || padding.trim().eq_ignore_ascii_case("none");

    // Handle OpenSSL "Salted__<8-byte salt><ciphertext>" passphrase format from CryptoJS.AES
    if !is_ecb && iv.is_empty() && raw_bytes.len() > 16 && &raw_bytes[..8] == b"Salted__" {
        let mut salt = [0u8; 8];
        salt.copy_from_slice(&raw_bytes[8..16]);
        let (k, derived_iv) = evp_bytes_to_key_aes256(&key, &salt);
        let mut ct = raw_bytes.split_off(16);
        let plain = Aes256CbcDec::new_from_slices(&k, &derived_iv)
            .map_err(|e| e.to_string())?
            .decrypt_padded_mut::<Pkcs7>(&mut ct)
            .map_err(|e| e.to_string())?;
        return Ok(String::from_utf8_lossy(plain).into_owned());
    }

    validate_aes_key(&key)?;

    if is_ecb {
        aes_ecb_decrypt_blocks(&key, &mut raw_bytes)?;
        let out = if no_pad {
            raw_bytes.as_slice()
        } else {
            pkcs7_unpad(&raw_bytes)?
        };
        return Ok(String::from_utf8_lossy(out).into_owned());
    }

    let iv_arr = validate_cbc_iv(&iv)?;
    if raw_bytes.is_empty() || raw_bytes.len() % 16 != 0 {
        return Err("AES-CBC ciphertext length must be a non-empty multiple of 16 bytes".into());
    }

    if no_pad {
        // Decrypt CBC blocks using raw block cipher + XOR chain.
        let mut prev = iv_arr;
        let mut plain = raw_bytes.clone();
        let mut scratch = raw_bytes;
        aes_ecb_decrypt_blocks(&key, &mut scratch)?;
        for (idx, chunk) in plain.chunks_exact_mut(16).enumerate() {
            let ct_block: [u8; 16] = chunk.try_into().unwrap();
            let dec_block = &scratch[idx * 16..(idx + 1) * 16];
            for i in 0..16 {
                chunk[i] = dec_block[i] ^ prev[i];
            }
            prev = ct_block;
        }
        return Ok(String::from_utf8_lossy(&plain).into_owned());
    }

    let plain = match key.len() {
        16 => Aes128CbcDec::new_from_slices(&key, &iv_arr)
            .map_err(|e| e.to_string())?
            .decrypt_padded_mut::<Pkcs7>(&mut raw_bytes)
            .map_err(|e| e.to_string())?,
        24 => Aes192CbcDec::new_from_slices(&key, &iv_arr)
            .map_err(|e| e.to_string())?
            .decrypt_padded_mut::<Pkcs7>(&mut raw_bytes)
            .map_err(|e| e.to_string())?,
        _ => Aes256CbcDec::new_from_slices(&key, &iv_arr)
            .map_err(|e| e.to_string())?
            .decrypt_padded_mut::<Pkcs7>(&mut raw_bytes)
            .map_err(|e| e.to_string())?,
    };
    Ok(String::from_utf8_lossy(plain).into_owned())
}

pub fn aes_encrypt_with_mode(
    plain: &str,
    key_raw: &str,
    iv_raw: &str,
    mode: &str,
    padding: &str,
) -> Result<String, String> {
    let key = decode_key_or_iv(key_raw, true)?;
    let iv = decode_key_or_iv(iv_raw, false)?;
    validate_aes_key(&key)?;
    let is_ecb = mode.trim().eq_ignore_ascii_case("ecb");
    let no_pad = padding.trim().eq_ignore_ascii_case("nopadding")
        || padding.trim().eq_ignore_ascii_case("none");
    let data = decode_tagged_bytes(plain);

    if is_ecb {
        let mut buf = if no_pad { data } else { pkcs7_pad(&data) };
        aes_ecb_encrypt_blocks(&key, &mut buf)?;
        return Ok(B64.encode(&buf));
    }

    let iv_arr = validate_cbc_iv(&iv)?;
    if no_pad {
        if data.len() % 16 != 0 {
            return Err("AES NoPadding plaintext length must be a multiple of 16 bytes".into());
        }
        let mut prev = iv_arr;
        let mut out = vec![0u8; data.len()];
        for (idx, chunk) in data.chunks_exact(16).enumerate() {
            let mut block = [0u8; 16];
            for i in 0..16 {
                block[i] = chunk[i] ^ prev[i];
            }
            aes_ecb_encrypt_blocks(&key, &mut block)?;
            out[idx * 16..(idx + 1) * 16].copy_from_slice(&block);
            prev = block;
        }
        return Ok(B64.encode(&out));
    }

    let mut buf = vec![0u8; data.len() + 16];
    buf[..data.len()].copy_from_slice(&data);
    let ct = match key.len() {
        16 => Aes128CbcEnc::new_from_slices(&key, &iv_arr)
            .map_err(|e| e.to_string())?
            .encrypt_padded_mut::<Pkcs7>(&mut buf, data.len())
            .map_err(|e| e.to_string())?,
        24 => Aes192CbcEnc::new_from_slices(&key, &iv_arr)
            .map_err(|e| e.to_string())?
            .encrypt_padded_mut::<Pkcs7>(&mut buf, data.len())
            .map_err(|e| e.to_string())?,
        _ => Aes256CbcEnc::new_from_slices(&key, &iv_arr)
            .map_err(|e| e.to_string())?
            .encrypt_padded_mut::<Pkcs7>(&mut buf, data.len())
            .map_err(|e| e.to_string())?,
    };
    Ok(B64.encode(ct))
}

pub fn aes_cbc_decrypt(cipher_b64: &str, key_raw: &str, iv_raw: &str) -> Result<String, String> {
    aes_decrypt_with_mode(cipher_b64, key_raw, iv_raw, "CBC", "Pkcs7")
}

pub fn aes_cbc_encrypt(plain: &str, key_raw: &str, iv_raw: &str) -> Result<String, String> {
    aes_encrypt_with_mode(plain, key_raw, iv_raw, "CBC", "Pkcs7")
}
