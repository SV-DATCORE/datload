const LOCAL_NAMES = /^localhost$|\.(localhost|local)$/
const LOCAL_IPV4 = /^(0|10|127|169\.254|172\.(1[6-9]|2\d|3[01])|192\.168)\./
// "::" covers this computer and IPv4 addresses written as IPv6
const LOCAL_IPV6 = /^\[(::|f[cd]|fe[89ab])/

/** True for this computer and for the devices of the local network: router, printer, file server... */
export function isLocalAddress(url: string): boolean {
    const host = new URL(url).hostname.toLowerCase().replace(/\.$/, "")
    const isIpv4 = /^\d+(\.\d+){3}$/.test(host)
    return LOCAL_NAMES.test(host) || LOCAL_IPV6.test(host) || (isIpv4 && LOCAL_IPV4.test(host))
}
