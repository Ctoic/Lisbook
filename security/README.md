# Update trust root

No production key has been provisioned. Release signing fails closed without security/update-root.pem. Generate the Ed25519 key offline on an authorized maintainer machine (OpenSSL 3):

    openssl genpkey -algorithm ED25519 -out lisbook-manifest-private.pem
    openssl pkey -in lisbook-manifest-private.pem -pubout -out update-root.pem

Commit only the reviewed public PEM to security/update-root.pem; never commit the private PEM. Store the base64-encoded private PEM only in the protected GitHub release-manifest environment secret LISBOOK_MANIFEST_KEY_BASE64. Keep an offline backup and require independent review for key changes. Do not send private keys through chat. Test keys are ephemeral and cannot replace the trust root. The signature currently gates release publication; installed clients still use native signer verification. Full TUF and native Ed25519 verification remain separate work.
