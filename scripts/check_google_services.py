"""Sanity-checks google-services.json for what Google sign-in needs, without printing secrets.

Fails the build if a package is missing; warns if the web OAuth client (created when the Google
sign-in provider is enabled in Firebase) is absent, because sign-in then can't work.
"""
import json
import sys

REQUIRED = {"app.mamenglish", "app.mamenglish.debug"}

d = json.load(open(sys.argv[1]))
clients = d.get("client", [])
packages = {c["client_info"]["android_client_info"]["package_name"] for c in clients}
web = any(o.get("client_type") == 3 for c in clients for o in c.get("oauth_client", []))
android_oauth = {c["client_info"]["android_client_info"]["package_name"] for c in clients
                 if any(o.get("client_type") == 1 for o in c.get("oauth_client", []))}
print("Firebase project:", d["project_info"]["project_id"])
print("Android apps:", sorted(packages))
print("Web OAuth client present:", web)
print("Apps with SHA fingerprint (Android OAuth client):", sorted(android_oauth))
missing = REQUIRED - packages
if missing:
    print(f"::error::google-services.json is missing apps: {sorted(missing)}. Add them in Firebase and download the file again.")
    sys.exit(1)
if not web:
    print("::warning::No web OAuth client: enable the Google provider in Firebase Authentication, then download google-services.json again.")
if REQUIRED - android_oauth:
    print(f"::warning::No SHA fingerprint registered for {sorted(REQUIRED - android_oauth)}: Google sign-in will fail on those builds.")
