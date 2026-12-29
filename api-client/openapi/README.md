# API description

`magnest-api.yaml` is a copy of the description that magnest-core publishes; never edit it here.

| | |
|---|---|
| API version | 1.5.0 |
| Source | magnest-core, commit `88b073f4edeaef0b61780edbc7a5524f098d5387`, release `v0.1.0-alpha.4` |
| File | `magnest-api.yaml` of that release |

To update: download the file from core's release (or build it there with `./gradlew :api-spec:bundleOpenApi`), copy it here, change this
table, then run `./gradlew :api-client:testAndroidHostTest`.

A new field that is `required` in a schema the app already reads breaks it with older servers: list such fields under `optionalFields`
in `build.gradle.kts`.
