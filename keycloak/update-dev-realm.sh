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

# Keycloak versions enforcing Admin REST token audience provide this built-in scope.
scopes=$("$kcadm" get client-scopes --config "$config_file" -r smartcast --fields id,name --format csv --noquotes)
while IFS=, read -r scope_id scope_name; do
    if [[ "${scope_name%$'\r'}" == "kc-admin-api" ]]; then
        client_id=$("$kcadm" get clients --config "$config_file" -r smartcast -q clientId=smartcast-admin \
            --fields id --format csv --noquotes)
        client_id=${client_id%$'\r'}
        "$kcadm" update "clients/$client_id/default-client-scopes/$scope_id" --config "$config_file" -r smartcast -n
        break
    fi
done <<< "$scopes"
