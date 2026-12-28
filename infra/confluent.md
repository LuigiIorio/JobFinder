# The Confluent account, step by step

**Not used now: it is the alternative.** On 28 December 2026 Confluent did not accept new accounts, so Kafka runs on a small server of ours ([why](../docs/07-services.md#decisions)).
To move there one day: this guide, then in `common-kafka.properties` the user and the password become the key and the secret of Confluent, and the two lines of the certificate go away.
The services see that it is a new Kafka and send everything again on their own. The two scripts named below were deleted: they are in the commit `2749177`.

Confluent keeps Kafka running for us: the three services leave their messages there ([why](../docs/07-services.md#decisions)).
All of this is done by hand, by the owner of the account. It takes about half an hour. The names of the buttons are those of 28 December 2026.

**When: on the day the services go online, not before.** The free credit (400 dollars) starts when the account is created and ends after 30 days.

**The keys never go in a chat, in an email or in a file.** Only in the script of step 6.

## 1. Create the account

1. Open <https://confluent.cloud/signup>, write name, email and a password, and confirm the email they send.
   Better with email and password than with "Sign in with Google": step 5 is simpler.
2. If it asks what you want to do, any answer is fine.

## 2. Create Kafka

1. Open the environment that is already there (`default`), then "Create cluster on my own", or "+ Add cluster".
2. Name `jobfinder`, type **Basic**, provider **AWS**, region **Stockholm (eu-north-1)**. The region cannot be changed later.
3. If it shows a package called "Stream Governance", take **Essentials**, which is free. **Not Advanced: it starts at 1 dollar an hour.**
4. "Launch cluster". It can ask for a card first: see step 3.

## 3. Card and maximum: the two things that avoid surprises

1. **Card.** "Billing & payment", "Payment details & contacts". The credit is used first.
   Without a card, after 30 days Confluent stops everything, and after 30 more days it deletes it.
2. **Maximum.** Open the cluster, "Settings", "Max cluster size for auto-scaling", number of eCKUs = **1**, "Update limit", "Update".
   The first unit is free, the others cost 0.14 dollars an hour, about 100 dollars a month each. With the maximum at 1 the cluster never grows.
3. **Emails.** The bell at the top, "Manage notifications", turn on "Billing and licensing".
   Confluent has no maximum in dollars: the maximum of point 2 is our protection.

## 4. Create the user of the app and its key

The app does not use your account, but a user of its own that can do very little (a "service account").

1. Open <https://confluent.cloud/settings/api-keys>, "Add API key".
2. "Service account", new, name `jobfinder-app`. "Next".
3. If it asks for an expiration, 1 year. Put a reminder in the calendar two weeks before.
4. Resource: "Kafka cluster", then the environment and `jobfinder`. "Next".
5. Name `jobfinder-app`, "Create API key". **The secret is shown only now**: leave the page open until step 6 is finished.

## 5. Give it the permissions

A new user can do nothing. This gives it only the messages whose name starts with `jobfinder.`.

Three codes are needed, and they are not secret:

| Code | Where |
|---|---|
| `env-...` | in the address of the page, when the cluster is open |
| `lkc-...` | in the same address, or in the settings of the cluster |
| `sa-...` | "Accounts & access", "Service accounts", `jobfinder-app` |

With Docker on, from the folder of the project:

```powershell
powershell -ExecutionPolicy Bypass -File infra\confluent-permissions.ps1 -Environment env-xxxxx -Cluster lkc-xxxxx -ServiceAccount sa-xxxxx
```

It asks for the email and the password of Confluent, which are not saved. At the end the list must have 4 lines, all with `jobfinder.`

## 6. Save the key on AWS

The address is in the settings of the cluster, "Bootstrap server". It looks like `pkc-xxxxx.eu-north-1.aws.confluent.cloud:9092`.

```powershell
powershell -ExecutionPolicy Bypass -File infra\save-service-keys.ps1
```

It asks for address, key and secret (the last two do not appear while typing), and **tries them before saving**: it creates the topics, writes a message and reads it back.
A new key can need some minutes: if it is refused, wait 5 minutes and try again. If it says "NOT OK", it also says which permission is missing.

It worked if the last line is `/jobfinder/kafka-secret saved`. Now the page with the secret can be closed.

## Later

- **The key is about to expire:** step 4 with the same service account (the permissions are already there), then step 6 with `-NewConfluentKey`.
  When the services are back, delete the old key on Confluent.
- **What it costs:** "Billing & payment". Expected: 0 for the cluster, some cents for the data.
- **Turning it off:** the services wait for Kafka to come back, and the site stays online with the ads it has. No ad is lost: Kafka only carries them, and they are all in the
  databases. To go on without Confluent, another Kafka is needed: only the address and the key change.

## Where this comes from

Read on the site of Confluent on 28 December 2026, without creating an account, so a button can have a slightly different name.

- [Free credit and its end](https://docs.confluent.io/cloud/current/get-started/free-trial.html), [prices](https://www.confluent.io/confluent-cloud/pricing/),
  [governance packages](https://docs.confluent.io/cloud/current/stream-governance/packages.html)
- [Limits of a Basic cluster](https://docs.confluent.io/cloud/current/clusters/cluster-types.html), [how to lower the maximum](https://docs.confluent.io/cloud/current/clusters/update-cluster.html),
  [keys](https://docs.confluent.io/cloud/current/security/authenticate/workload-identities/service-accounts/api-keys/manage-api-keys.html)
- [Permissions](https://docs.confluent.io/cloud/current/security/access-control/acls/overview.html) and
  [their command](https://docs.confluent.io/confluent-cli/current/command-reference/kafka/acl/confluent_kafka_acl_create.html)
