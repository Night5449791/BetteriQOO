//! Native core for Better iQOO.
//!
//! Handles shell execution (root / local), getprop parsing, bypass-charging state parsing
//! and charge-limit parsing. Exposed to Kotlin through JNI (`com.betteriqoo.manager.RustCore`).

use std::collections::HashMap;
use std::io::Read;
use std::process::{Command, Stdio};
use std::thread;
use std::time::{Duration, Instant};

use jni::objects::{JObject, JString};
use jni::sys::{jboolean, jfloat, jlong, jobject, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

fn execute(command: &str, root: bool, timeout_secs: u64) -> (i32, String, bool) {
    let mut cmd = if root {
        let mut c = Command::new("su");
        c.arg("-c").arg(command);
        c
    } else {
        let mut c = Command::new("sh");
        c.arg("-c").arg(command);
        c
    };
    cmd.stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());
    let mut child = match cmd.spawn() {
        Ok(child) => child,
        Err(e) => {
            return (127, format!("[{}] {}", e.kind(), e), false);
        }
    };

    let mut stdout_pipe = child.stdout.take();
    let mut stderr_pipe = child.stderr.take();
    let stdout_reader = thread::spawn(move || {
        let mut buf = Vec::new();
        if let Some(pipe) = stdout_pipe.as_mut() {
            let _ = pipe.read_to_end(&mut buf);
        }
        buf
    });
    let stderr_reader = thread::spawn(move || {
        let mut buf = Vec::new();
        if let Some(pipe) = stderr_pipe.as_mut() {
            let _ = pipe.read_to_end(&mut buf);
        }
        buf
    });

    let deadline = Instant::now() + Duration::from_secs(timeout_secs.max(1));
    let mut timed_out = false;
    let exit_code;
    loop {
        match child.try_wait() {
            Ok(Some(status)) => {
                exit_code = status.code().unwrap_or(1);
                break;
            }
            Ok(None) => {
                if Instant::now() >= deadline {
                    let _ = child.kill();
                    let _ = child.wait();
                    timed_out = true;
                    exit_code = 124;
                    break;
                }
                thread::sleep(Duration::from_millis(10));
            }
            Err(_) => {
                let _ = child.kill();
                let _ = child.wait();
                exit_code = 1;
                break;
            }
        }
    }

    let stdout = stdout_reader.join().unwrap_or_default();
    let stderr = stderr_reader.join().unwrap_or_default();
    let mut output = String::from_utf8_lossy(&stdout).into_owned();
    if !stderr.is_empty() {
        output.push_str(&String::from_utf8_lossy(&stderr));
    }
    (exit_code, output.trim().to_string(), timed_out)
}

/// Runs a command like Kotlin `Shell.run`: trimmed output, timeout marker and `[exit N]` suffix.
pub fn run_shell(command: &str, root: bool, timeout_secs: u64) -> String {
    let (exit_code, mut out, timed_out) = execute(command, root, timeout_secs);
    if timed_out {
        if !out.is_empty() {
            out.push('\n');
        }
        out.push_str(&format!("[timeout after {timeout_secs}s]"));
    }
    if exit_code != 0 {
        if !out.is_empty() {
            out.push('\n');
        }
        out.push_str(&format!("[exit {exit_code}]"));
    }
    out
}

/// Returns true when `su -c id` reports uid=0 within 8 seconds.
pub fn root_available() -> bool {
    let (exit_code, output, timed_out) = execute("id", true, 8);
    !timed_out && exit_code == 0 && output.contains("uid=0")
}

#[derive(Debug, PartialEq)]
pub struct BypassSnapshot {
    pub game: String,
    pub debug_force: String,
    pub disable_charge: String,
    pub keep_soc: String,
    pub keep_chg_soc: String,
    pub persist_on: bool,
    pub director_on: bool,
}

fn or_dash(value: Option<&str>) -> String {
    match value.map(|v| v.trim()) {
        Some(v) if !v.is_empty() && v != "null" => v.to_string(),
        _ => "—".to_string(),
    }
}

/// Parses the key=value output of `readBypassCommand()` (same rules as the Kotlin parser).
pub fn parse_bypass(text: &str) -> Option<BypassSnapshot> {
    let mut map: HashMap<&str, &str> = HashMap::new();
    for line in text.lines() {
        let Some(index) = line.find('=') else {
            continue;
        };
        if index == 0 {
            continue;
        }
        let key = line[..index].trim();
        if key.is_empty() || !key.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
            continue;
        }
        map.insert(key, line[index + 1..].trim());
    }
    let game = map.get("game").map(|s| s.trim().to_string()).unwrap_or_default();
    let debug = map.get("debug").map(|s| s.trim().to_string()).unwrap_or_default();
    let disable = map.get("disable").map(|s| s.trim().to_string()).unwrap_or_default();
    if game.is_empty() || debug.is_empty() || disable.is_empty() {
        return None;
    }
    let get = |key: &str| map.get(key).copied();
    Some(BypassSnapshot {
        game,
        debug_force: debug,
        disable_charge: disable,
        keep_soc: or_dash(get("keep")),
        keep_chg_soc: or_dash(get("keepchg")),
        persist_on: get("persistflag").map(str::trim) == Some("1")
            && get("persistsupport").map(str::trim) == Some("1")
            && get("allsupport").map(str::trim) == Some("1"),
        director_on: get("director").map(str::trim) == Some("1"),
    })
}

/// Extracts the first 2–3 digit number from a value and clamps it into 80–100.
pub fn parse_keep_soc(raw: &str) -> Option<f32> {
    let bytes = raw.as_bytes();
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i].is_ascii_digit() {
            let start = i;
            while i < bytes.len() && bytes[i].is_ascii_digit() {
                i += 1;
            }
            let len = i - start;
            if len >= 2 {
                let take = len.min(3);
                let digits = std::str::from_utf8(&bytes[start..start + take]).ok()?;
                if let Ok(value) = digits.parse::<f32>() {
                    return Some(value.clamp(80.0, 100.0));
                }
            }
        } else {
            i += 1;
        }
    }
    None
}

/// Parses `getprop` output lines of the form `[key]: [value]`.
pub fn parse_props(text: &str) -> Vec<(String, String)> {
    let mut result = Vec::with_capacity(4096);
    for line in text.lines() {
        if !line.starts_with('[') {
            continue;
        }
        let Some(sep) = line.find("]: [") else {
            continue;
        };
        if sep < 2 {
            continue;
        }
        let key = &line[1..sep];
        if key.is_empty() || key.contains(']') {
            continue;
        }
        let rest = &line[sep + 4..];
        if let Some(value) = rest.strip_suffix(']') {
            result.push((key.to_string(), value.to_string()));
        }
    }
    result
}

fn jstring_to_string(env: &mut JNIEnv, value: &JString) -> Option<String> {
    env.get_string(value).ok().map(Into::into)
}

fn string_array(env: &mut JNIEnv, items: &[String]) -> jobject {
    let array = match env.new_object_array(items.len() as i32, "java/lang/String", JObject::null()) {
        Ok(array) => array,
        Err(_) => return std::ptr::null_mut(),
    };
    for (index, item) in items.iter().enumerate() {
        if let Ok(value) = env.new_string(item) {
            let _ = env.set_object_array_element(&array, index as i32, &value);
        }
    }
    let object: JObject = array.into();
    object.into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_betteriqoo_manager_RustCore_nativeRunShell(
    mut env: JNIEnv,
    _this: JObject,
    command: JString,
    root: jboolean,
    timeout_secs: jlong,
) -> jstring {
    let Some(cmd) = jstring_to_string(&mut env, &command) else {
        return std::ptr::null_mut();
    };
    let timeout = if timeout_secs <= 0 { 25 } else { timeout_secs as u64 };
    let output = run_shell(&cmd, root != JNI_FALSE, timeout);
    match env.new_string(output) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_betteriqoo_manager_RustCore_nativeRootAvailable(
    _env: JNIEnv,
    _this: JObject,
) -> jboolean {
    if root_available() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_betteriqoo_manager_RustCore_nativeParseBypass(
    mut env: JNIEnv,
    _this: JObject,
    text: JString,
) -> jobject {
    let Some(input) = jstring_to_string(&mut env, &text) else {
        return std::ptr::null_mut();
    };
    let Some(snapshot) = parse_bypass(&input) else {
        return std::ptr::null_mut();
    };
    let items = [
        snapshot.game,
        snapshot.debug_force,
        snapshot.disable_charge,
        snapshot.keep_soc,
        snapshot.keep_chg_soc,
        if snapshot.persist_on { "1".to_string() } else { "0".to_string() },
        if snapshot.director_on { "1".to_string() } else { "0".to_string() },
    ];
    string_array(&mut env, &items)
}

#[no_mangle]
pub extern "system" fn Java_com_betteriqoo_manager_RustCore_nativeParseKeepSoc(
    mut env: JNIEnv,
    _this: JObject,
    raw: JString,
) -> jfloat {
    let Some(input) = jstring_to_string(&mut env, &raw) else {
        return -1.0;
    };
    parse_keep_soc(&input).unwrap_or(-1.0)
}

#[no_mangle]
pub extern "system" fn Java_com_betteriqoo_manager_RustCore_nativeParseProps(
    mut env: JNIEnv,
    _this: JObject,
    text: JString,
) -> jobject {
    let Some(input) = jstring_to_string(&mut env, &text) else {
        return std::ptr::null_mut();
    };
    let props = parse_props(&input);
    let mut flat = Vec::with_capacity(props.len() * 2);
    for (key, value) in props {
        flat.push(key);
        flat.push(value);
    }
    string_array(&mut env, &flat)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn shell_run_formats_output_and_exit_code() {
        assert_eq!(run_shell("printf 'hello'", false, 5), "hello");
        let out = run_shell("echo oops >&2; exit 3", false, 5);
        assert!(out.contains("oops"));
        assert!(out.ends_with("[exit 3]"));
    }

    #[test]
    fn keep_soc_extracts_first_number() {
        assert_eq!(parse_keep_soc("vote:80,6:80,"), Some(80.0));
        assert_eq!(parse_keep_soc("100"), Some(100.0));
        assert_eq!(parse_keep_soc("50"), Some(80.0));
        assert_eq!(parse_keep_soc("abc"), None);
        assert_eq!(parse_keep_soc("7"), None);
    }

    #[test]
    fn bypass_parse_matches_kotlin_rules() {
        let text = "game=1\ndebug=0\ndisable=0\nkeep=vote:85,6:85,\nkeepchg=90\npersistflag=1\npersistsupport=1\nallsupport=1\ndirector=1\n";
        let snapshot = parse_bypass(text).expect("valid bypass");
        assert_eq!(snapshot.game, "1");
        assert_eq!(snapshot.debug_force, "0");
        assert_eq!(snapshot.disable_charge, "0");
        assert_eq!(snapshot.keep_soc, "vote:85,6:85,");
        assert_eq!(snapshot.keep_chg_soc, "90");
        assert!(snapshot.persist_on);
        assert!(snapshot.director_on);
        assert!(parse_bypass("game=1\ndebug=0\n").is_none());
    }

    #[test]
    fn props_parse_handles_values_with_brackets() {
        let text = "[ro.product.model]: [V2445A]\n[gsm.sim.preiccid_0]: [[REDACT]]\nnot a prop\n";
        let props = parse_props(text);
        assert_eq!(props.len(), 2);
        assert_eq!(props[0], ("ro.product.model".to_string(), "V2445A".to_string()));
        assert_eq!(props[1], ("gsm.sim.preiccid_0".to_string(), "[REDACT]".to_string()));
    }
}
