//! Modo B (experimental): conexión inversa PC → móvil para equipos sin permisos
//! de administrador donde el Firewall de Windows bloquea el tráfico entrante.
//!
//! El PC abre la conexión TCP saliente hacia el móvil, presenta el PIN de un
//! solo uso que muestra la app móvil y, una vez aceptado, reutiliza el mismo
//! canal de control y telemetría que el Modo A.

use crate::state::{LockTolerant, ReverseStatus, SharedState};
use crate::tr;
use serde_json::json;
use std::io::Write;
use std::net::{IpAddr, Ipv4Addr, SocketAddr, TcpStream};
use std::time::Duration;

/// Tiempo máximo de espera al abrir el TCP saliente hacia el móvil.
const CONNECT_TIMEOUT: Duration = Duration::from_secs(5);

/// Prefijo `/24` de la IP local (p. ej. `192.168.1.`) para sugerir al usuario
/// escribir solo el último octeto cuando ambos dispositivos están en la misma LAN.
pub fn lan_prefix(local_ip: IpAddr) -> Option<String> {
    match local_ip {
        IpAddr::V4(v4) if !v4.is_loopback() && !v4.is_unspecified() => {
            let [a, b, c, _] = v4.octets();
            Some(format!("{a}.{b}.{c}."))
        }
        _ => None,
    }
}

/// Normaliza y valida el PIN corto (exactamente 4 dígitos ASCII).
pub fn normalize_pin(input: &str) -> Option<String> {
    let trimmed = input.trim();
    if trimmed.len() == 4 && trimmed.bytes().all(|b| b.is_ascii_digit()) {
        Some(trimmed.to_owned())
    } else {
        None
    }
}

/// Resuelve el destino introducido por el usuario en el formulario de Modo B:
/// - Último octeto (`108` o `108:26761`) si `local_ip` es IPv4 no loopback.
/// - IP completa (`192.168.1.108`) usando `default_port`.
/// - `IP:puerto` explícito (`192.168.1.108:34567`).
pub fn resolve_target(
    input: &str,
    local_ip: IpAddr,
    default_port: u16,
) -> Result<SocketAddr, &'static str> {
    let trimmed = input.trim();
    if trimmed.is_empty() {
        return Err("empty");
    }

    // 1) IP:puerto completo (IPv4 o [IPv6]:puerto)
    if let Ok(addr) = trimmed.parse::<SocketAddr>() {
        if addr.port() == 0 {
            return Err("bad_port");
        }
        return Ok(addr);
    }

    // 2) IP completa sin puerto
    if let Ok(ip) = trimmed.parse::<IpAddr>() {
        return Ok(SocketAddr::new(ip, default_port));
    }

    // 3) Solo último octeto (opcionalmente con :puerto) sobre la /24 local
    if let IpAddr::V4(v4) = local_ip {
        if !v4.is_loopback() && !v4.is_unspecified() {
            let (octet_str, port) = match trimmed.split_once(':') {
                Some((o, p)) => {
                    let parsed_port = p.trim().parse::<u16>().map_err(|_| "bad_port")?;
                    if parsed_port == 0 {
                        return Err("bad_port");
                    }
                    (o.trim(), parsed_port)
                }
                None => (trimmed, default_port),
            };
            if let Ok(last) = octet_str.parse::<u8>() {
                if last > 0 && last < 255 {
                    let [a, b, c, _] = v4.octets();
                    return Ok(SocketAddr::new(IpAddr::V4(Ipv4Addr::new(a, b, c, last)), port));
                }
            }
        }
    }

    Err("bad_host")
}

/// Inicia una conexión saliente de Modo B en un hilo propio. No bloquea la UI ni
/// altera el listener del Modo A.
pub fn connect(shared: SharedState, target: SocketAddr, pin: String) {
    let Some(ctx) = super::context() else {
        shared.lock_tolerant().reverse_status =
            ReverseStatus::Error(tr!("reverse.err_not_ready").to_owned());
        return;
    };

    {
        let mut s = shared.lock_tolerant();
        s.reverse_status = ReverseStatus::Connecting(target.to_string());
    }

    let _ = std::thread::Builder::new()
        .name("pmp-reverse-connect".into())
        .spawn(move || {
            crate::log_line!("[Modo B] Conectando TCP saliente a {target}...");
            let mut stream = match TcpStream::connect_timeout(&target, CONNECT_TIMEOUT) {
                Ok(s) => s,
                Err(e) => {
                    crate::log_line!("[Modo B] Error TCP saliente hacia {target}: {e}");
                    let msg = match e.kind() {
                        std::io::ErrorKind::TimedOut => tr!("reverse.err_timeout", target),
                        std::io::ErrorKind::ConnectionRefused => tr!("reverse.err_refused", target),
                        _ => tr!("reverse.err_io", target, e),
                    };
                    shared.lock_tolerant().reverse_status = ReverseStatus::Error(msg);
                    return;
                }
            };

            let _ = stream.set_nodelay(true);
            let _ = stream.set_read_timeout(Some(Duration::from_secs(5)));
            let _ = stream.set_write_timeout(Some(Duration::from_secs(5)));

            let auth = json!({
                "m": "reverse_hello",
                "pv": 1,
                "pin": pin,
                "name": ctx.pairing.name,
                "token": ctx.pairing.token,
            });
            let mut line = auth.to_string();
            line.push('\n');

            crate::log_line!("[Modo B] TCP conectado con {target}; enviando PIN de autenticación");
            if let Err(e) = stream.write_all(line.as_bytes()) {
                crate::log_line!("[Modo B] Error enviando reverse_hello a {target}: {e}");
                shared.lock_tolerant().reverse_status =
                    ReverseStatus::Error(tr!("reverse.err_io", target, e));
                return;
            }

            // A partir de aquí se reutiliza el mismo flujo de control que en Modo A.
            super::control::handle_reverse(stream, &shared, &ctx.sessions, &ctx.pairing, &ctx.hub);
        });
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn resuelve_ultimo_octeto_en_misma_lan() {
        let local = IpAddr::V4(Ipv4Addr::new(192, 168, 1, 105));
        assert_eq!(
            resolve_target("42", local, 26761),
            Ok(SocketAddr::new(IpAddr::V4(Ipv4Addr::new(192, 168, 1, 42)), 26761))
        );
        assert_eq!(
            resolve_target("42:30000", local, 26761),
            Ok(SocketAddr::new(IpAddr::V4(Ipv4Addr::new(192, 168, 1, 42)), 30000))
        );
    }

    #[test]
    fn resuelve_ip_completa_con_y_sin_puerto() {
        let local = IpAddr::V4(Ipv4Addr::new(192, 168, 1, 105));
        assert_eq!(
            resolve_target("10.0.0.15", local, 26761),
            Ok(SocketAddr::new(IpAddr::V4(Ipv4Addr::new(10, 0, 0, 15)), 26761))
        );
        assert_eq!(
            resolve_target(" 10.0.0.15:27000 ", local, 26761),
            Ok(SocketAddr::new(IpAddr::V4(Ipv4Addr::new(10, 0, 0, 15)), 27000))
        );
    }

    #[test]
    fn rechaza_destinos_invalidos_y_puerto_cero() {
        let local = IpAddr::V4(Ipv4Addr::new(192, 168, 1, 105));
        assert!(resolve_target("", local, 26761).is_err());
        assert!(resolve_target("0", local, 26761).is_err());
        assert!(resolve_target("255", local, 26761).is_err());
        assert!(resolve_target("192.168.1.42:0", local, 26761).is_err());
        assert!(resolve_target("hola", local, 26761).is_err());
    }

    #[test]
    fn valida_pin_de_cuatro_digitos() {
        assert_eq!(normalize_pin(" 1234 "), Some("1234".to_owned()));
        assert_eq!(normalize_pin("0000"), Some("0000".to_owned()));
        assert_eq!(normalize_pin("123"), None);
        assert_eq!(normalize_pin("12345"), None);
        assert_eq!(normalize_pin("12a4"), None);
    }

    #[test]
    fn calcula_prefijo_lan_solo_para_ipv4_real() {
        assert_eq!(
            lan_prefix(IpAddr::V4(Ipv4Addr::new(192, 168, 1, 105))),
            Some("192.168.1.".to_owned())
        );
        assert_eq!(lan_prefix(IpAddr::V4(Ipv4Addr::LOCALHOST)), None);
    }
}
