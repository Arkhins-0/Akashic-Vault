# Sync Worker

The cloud side of Akashic Vault's sync: a Cloudflare Worker in front of an R2 bucket. Vaults are encrypted
on the device before they're sent; the Worker can't read them. It checks the Firebase sign-in token, keeps
each account to its own files, and makes sure two devices can't overwrite each other's changes.

| Deployment | Bucket | Used by |
|---|---|---|
| `akashic-sync` | `akashic-vault` | every build of the app |
| `akashic-sync-test` (`--env test`) | `akashic-vault-beta` | trying changes; takes accounts without a confirmed email |

## Deploy

```powershell
cd cloud/sync
npx wrangler login          # once
npx wrangler deploy --env test
npx wrangler deploy
```

No keys go into the app or this folder: the Worker reaches R2 through the `VAULTS` binding in
`wrangler.toml`, and Firebase's public signing keys are fetched from Google.

## How a vault is kept

```
u/<uid>/head.json        the index: key slots, check, deletions, each item's id, type, time and hash
u/<uid>/i/<id>.<sha1>    one item, sealed on the device, named by its SHA-1
```

A sync reads the index (or just learns it hasn't changed), fetches the items that are newer than the
device's, merges, sends the items the cloud doesn't have, and commits the new index only if nobody else
committed meanwhile. Items the new index no longer names are deleted.
