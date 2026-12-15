import {describe, expect, it} from "vitest";
import {isLocalAddress} from "~/utils/LocalAddress";

describe("isLocalAddress", () => {
    it.each([
        "http://localhost:8080/a", "http://app.localhost/a", "http://nas.local/a", "http://127.0.0.1/a", "http://0.0.0.0/a",
        "http://10.1.2.3/a", "http://172.16.0.1/a", "http://172.31.0.1/a", "http://192.168.0.1/a", "http://169.254.1.1/a",
        "http://[::1]/a", "http://[fd00::1]/a", "http://[fe80::1]/a", "http://[::ffff:192.168.0.1]/a", "http://3232235521/a",
    ])("recognizes %s", url => expect(isLocalAddress(url)).toBe(true))

    it.each([
        "https://site.test/a", "https://8.8.8.8/a", "http://172.15.0.1/a", "http://172.32.0.1/a", "http://11.0.0.1/a",
        "https://localhost.site.test/a", "https://10.site.test/a", "https://fd.site.test/a", "http://[2001:db8::1]/a",
    ])("leaves %s alone", url => expect(isLocalAddress(url)).toBe(false))
})
