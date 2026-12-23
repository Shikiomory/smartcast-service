#!/usr/bin/env bash
set -euo pipefail

kcadm=/opt/keycloak/bin/kcadm.sh
config_dir=$(mktemp -d)
config_file="$config_dir/kcadm.config"
trap 'rm -f -- "$config_file"; rmdir -- "$config_dir"' EXIT

"$kcadm" config credentials --config "$config_file" --server "http://localhost:8080${KC_HTTP_RELATIVE_PATH:-}" --realm master \
    --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD"

if ! "$kcadm" get roles/USER --config "$config_file" -r smartcast --fields name >/dev/null; then
    "$kcadm" create roles --config "$config_file" -r smartcast -s name=USER
fi

"$kcadm" add-roles --config "$config_file" -r smartcast --uusername service-account-smartcast-admin \
    --cclientid realm-management --rolename manage-users --rolename view-realm
"$kcadm" add-roles --config "$config_file" -r smartcast --rname default-roles-smartcast --rolename USER

"$kcadm" update realms/smartcast --config "$config_file" \
    -s loginTheme=smartcast \
    -s internationalizationEnabled=true \
    -s 'supportedLocales=["ru"]' \
    -s defaultLocale=ru