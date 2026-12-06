#!/usr/bin/env bash
# One-time: create the Bastion release key and store it as GitHub Actions secrets
# (004 contracts/release-workflow.md). You type the password; it is never echoed or saved.
set -euo pipefail

REPO="${1:-joowdx/bastion}"
KEYSTORE="${BASTION_KEYSTORE:-$HOME/bastion-release.jks}"
ALIAS=bastion

if [[ -e "$KEYSTORE" ]]; then
  echo "$KEYSTORE already exists; not overwriting it. Delete or move it first if you mean to." >&2
  exit 1
fi

read -r -s -p "New release key password (min 6 chars): " BASTION_PW; echo
read -r -s -p "Repeat it: " BASTION_PW2; echo
if [[ "$BASTION_PW" != "$BASTION_PW2" || ${#BASTION_PW} -lt 6 ]]; then
  echo "Passwords differ or are shorter than 6 characters." >&2
  exit 1
fi
unset BASTION_PW2
export BASTION_PW

keytool -genkeypair -keystore "$KEYSTORE" -storetype PKCS12 -alias "$ALIAS" \
  -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=Bastion" \
  -storepass:env BASTION_PW -keypass:env BASTION_PW
chmod 600 "$KEYSTORE"

base64 -i "$KEYSTORE" | gh secret set BASTION_KEYSTORE_B64 --repo "$REPO"
printf %s "$ALIAS" | gh secret set BASTION_KEY_ALIAS --repo "$REPO"
printf %s "$BASTION_PW" | gh secret set BASTION_KEYSTORE_PASSWORD --repo "$REPO"
printf %s "$BASTION_PW" | gh secret set BASTION_KEY_PASSWORD --repo "$REPO"
unset BASTION_PW

echo
echo "Done. Key: $KEYSTORE (alias $ALIAS). Back it up offline with its password:"
echo "without them no device running a release can take another update."
gh secret list --repo "$REPO"
