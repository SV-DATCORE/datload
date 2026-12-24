/**
 * Public key that gives the manually installed (unpacked) extension the same id on every computer.
 * The desktop app only accepts native messages from known ids, so this value and
 * INTEGRATION_CHROME_EXTENSION_ORIGINS in shared/app/build.gradle.kts must stay in sync.
 *
 * It is a public key: the private half was never stored. Store builds leave it out,
 * because Chrome Web Store and Edge Add-ons assign their own ids.
 */
export const UNPACKED_EXTENSION_PUBLIC_KEY =
    "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAs6FC9tzyAsYgdtwrHKti5BPTubUxZcSjweUJE9OfR267wxMKPWL0DCPF90rknS5TYNWTHaZtm8gD7q8FH7nrBw9EfgoHjeP8L73DEaQ1CP91weY+nt9gz+JppyD1gBSF+fmQxsAXZLXWfwPDxNmVAPHTPBR6mWdh7H3ZGaRI0p2+8SrwTJWJRqpZQEXY3VaA8q7PIrkIdSFvugsYpPj45CgwxIbpFmqe4B1Q6Emr20+Z8FAuYdylY6uvXpgG3quhSf1CSPsmtBjgFd26fSBycQMrGmPIz5rrEU9par3PDSRBJnL1KXmmfuH+kMBZYTPqkfZuzTlUzdZPtYQpi5JF5wIDAQAB"

export const UNPACKED_EXTENSION_ID = "olldjghhmikjjinkpcfbdhfoneocclhh"

/** Given by Chrome Web Store, which also serves Edge, Opera, Brave and Vivaldi. Same value in gradle.properties. */
export const CHROME_STORE_EXTENSION_ID = "knaphjlfljpplcijbkbcijehogiflnoe"

export const FIREFOX_EXTENSION_ID = "firefox-integration@svdatcore.com"
