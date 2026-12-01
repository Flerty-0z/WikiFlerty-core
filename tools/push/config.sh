#!/usr/bin/env bash
set -e
T="$1"
P="$2"
[ -n "$T" ] && [ -n "$P" ] || exit 0
api() { curl -sS -H "Authorization: Bearer $T" -H "x-goog-user-project: $P" "$@"; }
APP=$(api "https://firebase.googleapis.com/v1beta1/projects/$P/androidApps" | jq -r '[.apps[]? | select(.packageName=="com.flerty.wikiflerty")][0].appId // empty')
[ -n "$APP" ] || { echo "push: no app"; exit 0; }
CFG=$(api "https://firebase.googleapis.com/v1beta1/projects/$P/androidApps/$APP/config" | jq -r '.configFileContents // empty' | base64 -d)
[ -n "$CFG" ] || { echo "push: no config"; exit 0; }
KEY=$(echo "$CFG" | jq -r '.client[] | select(.client_info.android_client_info.package_name=="com.flerty.wikiflerty") | .api_key[0].current_key' | head -1)
echo "::add-mask::$KEY"
echo "::add-mask::$APP"
NUM=$(echo "$CFG" | jq -r '.project_info.project_number')
{
  echo "FCM_APP_ID=$APP"
  echo "FCM_API_KEY=$KEY"
  echo "FCM_PROJECT=$P"
  echo "FCM_SENDER=$NUM"
} >> "$GITHUB_ENV"
echo "push: config ready"
