# Lab 04 - Git backend

## Part A: Theory behind the lab

**Default behaviour:** the server's default backend is git. Lab 1 switched it off with `native`; now we remove that profile and set the git properties.

**Properties (all under `spring.cloud.config.server.git`)**

| Property | What it does |
|---|---|
| `uri` | The repository to read. |
| `search-paths` | Folder(s) inside the repo that hold the config files. Without it the server looks at the repo root. |
| `default-label` | Branch used when the client sends no label. |
| `clone-on-start` | `true`: clone at startup, so a bad `uri` fails at startup. `false` (default): clone on the first request. |
| `refresh-rate` | Seconds between fetches. `0` (default) = fetch on every request. |

**Labels now work.** `/{label}/demo-dev.yml` or `/demo/dev/{label}` selects a branch or tag. The JSON field `version` is the git commit id the answer came from.

Flow of one request:

```
GET /feature-x/demo-dev.yml
  -> server fetches from the remote (refresh-rate = 0: every request)
  -> checks out branch feature-x in its local clone
  -> reads config-repo/ (search-paths)
  -> answers (404 if the label does not exist)
```

**Only committed files are served.** Edits you have not committed are never seen.

**This project's setup (important):**
- A `file:` URI that points at a normal repo makes the server work *inside that repo*: it checks out labels and pulls from `origin`. Pointing it at your working copy can move your branch and discard your edits.
- A `file:` URI also cannot point at a bare repo (`No .git at ...`).
- So we give the server its own clone, `config-clone/`, made with `git clone . config-clone` and ignored by git. The server pulls committed changes from the project (that clone's `origin`) into it.
- With a real remote (GitHub, GitLab) you would put its `https://` URI here instead and skip the clone.

## Part B: Play around with the lab

Setup once: `git clone . config-clone` (from the project root).

Run:

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
curl localhost:8888/demo/dev
```

Look for: property source names ending in `config-clone/config-repo/demo-dev.yml`, and `version` equal to the latest commit id (`git rev-parse HEAD`).

**Experiment 1 - another option: use a label.** Create a branch and commit a change:
`git checkout -b feature-x`, change `greeting` in `config-repo/demo-dev.yml`, commit, `git checkout main`. Call `curl localhost:8888/feature-x/demo-dev.yml`. Result: `greeting: hello from feature-x`, while `/demo-dev.yml` still shows the main value. Why: the label picks the branch (Part A). Delete the branch afterwards: `git branch -D feature-x`.

**Experiment 2 - change `refresh-rate`.** Set it to `60`, commit a change on main, call `/demo-dev.yml` straight away. Expected result: the old value, for up to 60 seconds. Why: the server skips the fetch inside that window. Set it back to `0`.

**Experiment 3 - break it on purpose.** Edit `config-repo/demo-dev.yml` without committing and call `/demo-dev.yml`. Result: your edit is missing. Why: only committed files are served. Then call `/nope/demo-dev.yml`: HTTP 404, unlike the native backend in Lab 2, which silently ignored labels.
