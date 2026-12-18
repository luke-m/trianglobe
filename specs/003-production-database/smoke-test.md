# 003 — Smoke test against production (manual, by Lukas)

Covers spec AC 13 and AC 17 (plus a look at AC 1–3 and 6 on the instance). Run it after
`terraform apply`, once the new instance has booted. Booting takes about 3–5 minutes:
installing Docker and pulling the images.

The steps assume `bash`/`zsh`. You copy the session id from step 2 by hand.

```bash
APP=http://63.180.155.186        # or: terraform -chdir=infra output -raw app_url
DEVICE=$(uuidgen)
```

## 1. The app is up

```bash
curl -i $APP/api/health
```

Expect `200` and `{"status":"ok","version":"…"}`. While the instance is still booting,
you get no answer at all. Wait a minute and try again.

## 2. Start today's session

```bash
curl -i -X POST $APP/api/sessions -H "X-Device-Id: $DEVICE"
```

Expect `201 Created` (run it again: `200`, the same session) and:
- `questionText` = `Locate the five largest French-speaking cities`
- `guessBudget` 8, `guessesRemaining` 8, `targetCount` 5
- `completed` false, `guesses` empty
- **no city name and no coordinates anywhere** in the answer

```bash
SESSION=<sessionId from the answer>
```

## 3. A miss

```bash
curl -i -X POST $APP/api/sessions/$SESSION/guesses -H "X-Device-Id: $DEVICE" \
  -H 'Content-Type: application/json' -d '{"lat": 0, "lng": 0}'
```

Expect `result` = `MISS`, a `distanceKm` (about 740: Abidjan is the closest), `seq` 1,
`guessesRemaining` 7. **No city name** in the answer.

## 4. Five hits

Run them one after another:

```bash
guess() { curl -s -X POST $APP/api/sessions/$SESSION/guesses -H "X-Device-Id: $DEVICE" \
  -H 'Content-Type: application/json' -d "{\"lat\": $1, \"lng\": $2}"; echo; }
guess -4.44 15.27    # Kinshasa
guess 48.86 2.35     # Paris
guess 5.36 -4.01     # Abidjan
guess 45.50 -73.57   # Montreal
guess 14.72 -17.47   # Dakar
```

Expect each time `result` = `HIT` with the city's `targetName`, its `rank` and
`points` 100. On the last one: `completed` true, `guessesRemaining` 2.

## 5. The result

```bash
curl -i $APP/api/sessions/$SESSION/result -H "X-Device-Id: $DEVICE"
```

Expect `200`: all five targets with coordinates, all six guesses, and the score:
`targetsFound` 5, `unusedGuesses` 2, `pointsForTargets` 500, `pointsForUnusedGuesses` 50,
`total` 550.

## 6. The rules hold

```bash
# no guess after the end → 409
curl -i -X POST $APP/api/sessions/$SESSION/guesses -H "X-Device-Id: $DEVICE" \
  -H 'Content-Type: application/json' -d '{"lat": 0, "lng": 0}'

# someone else's session → 404
curl -i $APP/api/sessions/$SESSION/result -H "X-Device-Id: $(uuidgen)"

# Swagger UI is off in production → 404
curl -i $APP/swagger-ui.html
```

## 7. Optional: a look inside the instance (AC 1–3, 6)

Shell via SSM: `aws ssm start-session --target $(terraform -chdir=infra output -raw instance_id)`.
Then:

```bash
sudo docker ps                     # two containers: trianglobe and trianglobe-db;
                                   # PORTS shows 0.0.0.0:80->8080 only for the app,
                                   # just 5432/tcp (not published) for the db
free -m                            # Swap: 1023 total
sudo ls -l /etc/trianglobe         # db.env, app.env: -rw------- root
sudo docker inspect -f '{{.Name}} OOMKilled={{.State.OOMKilled}} restarts={{.RestartCount}}' trianglobe trianglobe-db
# the password must not be in the boot log (expect 0; the password itself is never printed)
sudo grep -cF "$(sudo sed -n 's/^POSTGRES_PASSWORD=//p' /etc/trianglobe/db.env)" /var/log/cloud-init-output.log
```

## If something fails

- **No answer at all after 10 minutes:** look at the boot log via SSM:
  `sudo tail -50 /var/log/cloud-init-output.log`.
- **`health` fails, or `5xx` responses:** check the app log with
  `sudo docker logs trianglobe | tail -50`.
- **Step 2 says no puzzle today:** the sample switch is missing, so check
  `sudo grep SAMPLEPUZZLE /etc/trianglobe/app.env`. Do not `cat` the whole file, because
  it holds the password.

## Sign-off

Record date and result in [spec.md](spec.md) under "Acceptance sign-off".
