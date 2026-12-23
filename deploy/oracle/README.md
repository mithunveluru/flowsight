# Run FlowSight on a free Oracle Cloud server

The website stays on Vercel. One Oracle server runs the backend, the ML service
and the database. Follow the steps in order. The live site keeps using Render
until step 8, so nothing breaks while you set this up.

Oracle's screens change now and then. If a label differs slightly, pick the
closest one.

## 1. Create the Oracle account

1. Go to <https://www.oracle.com/cloud/free/> and choose **Start for free**.
2. Choose your **home region** carefully. It cannot be changed, and free servers
   only work there. Pick one close to your users.
3. Enter a card when asked. It is an identity check. Do **not** choose
   "Upgrade to Pay As You Go": a free account cannot be billed.
4. Turn on two-step sign-in when it is offered.

## 2. Create the server

Menu > **Compute** > **Instances** > **Create instance**.

| Setting | Choose |
|---|---|
| Name | `flowsight` |
| Image | **Canonical Ubuntu 24.04** |
| Shape | **Ampere** > `VM.Standard.A1.Flex`, 1 OCPU, 4 GB memory |
| Networking | Create a new virtual cloud network, public subnet, **assign a public IPv4 address** |
| SSH keys | **Generate a key pair**, then **download the private key** |
| Boot volume | Leave the default size |

The page must say **Always Free-eligible** next to the shape. Press **Create**.
When the state is *Running*, copy the **Public IP address**.

"Out of host capacity" means the free servers in your region are taken. Try
another availability domain in the same form, or try again later.

Why 4 GB and not the maximum: Oracle may take back a free server whose
processor, network and memory all stay under 20% for 7 days. A small server
is easier to keep above that line.

## 3. Open the web ports

On the instance page, open the **subnet** link, then its **security list** >
**Add ingress rules**. Add one rule:

| Field | Value |
|---|---|
| Source CIDR | `0.0.0.0/0` |
| IP protocol | TCP |
| Destination port range | `80,443` |

Do not open any other port. SSH (22) is already open.

## 4. Get a free address

1. Go to <https://www.duckdns.org> and sign in.
2. Type a name, for example `flowsight-api`, and press **add domain**.
3. Put the server's public IP in **current ip** and press **update ip**.

Your backend address is now `flowsight-api.duckdns.org`. Use your own name
wherever this guide says that.

## 5. Connect to the server

On your own computer, with your key file name and your server's IP:

```bash
mkdir -p ~/.ssh
mv ~/Downloads/ssh-key-*.key ~/.ssh/oracle-flowsight.key
chmod 600 ~/.ssh/oracle-flowsight.key
ssh -i ~/.ssh/oracle-flowsight.key ubuntu@YOUR_SERVER_IP
```

Type `yes` the first time. Everything in steps 6, 7 and 9 is typed in this window.

## 6. Install and start FlowSight

```bash
git clone https://github.com/mithunveluru/flowsight.git
cd flowsight/deploy/oracle
./setup.sh
```

It asks for your backend address (`flowsight-api.duckdns.org`), your website
address, your Brevo sender email and your Brevo API key. All other secrets are
created for you and saved in `.env`, which never leaves the server.

Log out and in again, then start it:

```bash
exit
ssh -i ~/.ssh/oracle-flowsight.key ubuntu@YOUR_SERVER_IP
cd flowsight/deploy/oracle
docker compose up -d --build
```

The first build can take 10 minutes or more. Then check it:

```bash
curl https://flowsight-api.duckdns.org/actuator/health
```

You want `"status":"UP"`. If not, see [Problems](#problems).

## 7. Copy your data from Neon

People cannot sign in between here and the end of step 8, so pick a quiet time.

1. In Render, open the backend service > **Settings** > **Suspend**. This stops
   new data arriving during the copy. Do not delete it.
2. In Neon, open **Connect**, turn **Connection pooling off**, and copy the
   connection string. It starts with `postgresql://` and contains your password.
3. On the server, paste it when the prompt appears. It stays hidden.

```bash
read -rsp "Neon connection string: " NEON; echo
docker run --rm -e NEON="$NEON" postgres:18-alpine sh -c 'pg_dump "$NEON" -Fc' > neon.dump
unset NEON
./restore.sh neon.dump
docker compose up -d
```

`restore.sh` asks for a `yes`, then prints the number of users. Check that it
looks right. It only replaces the server's database. Neon is never changed.

## 8. Point the website at the new server

1. In Vercel, open the project > **Settings** > **Environment Variables**.
2. Change `NEXT_PUBLIC_API_URL` to `https://flowsight-api.duckdns.org`, with no
   slash at the end.
3. Open **Deployments**, and choose **Redeploy** on the newest one. The new value
   only takes effect in a new build.

Then test on the live site: sign in with an existing account, scan a receipt,
import a CSV, and request a password reset. People may need to sign in again.

To go back: resume the Render service, restore the old value in Vercel, and
redeploy. Anything saved on the new server in the meantime stays there.

## 9. Turn on nightly backups

First, somewhere outside the server to keep them:

1. Oracle menu > **Storage** > **Buckets** > **Create bucket**, named
   `flowsight-backups`. Keep it private.
2. Open the bucket > **Pre-authenticated requests** > **Create**. Choose
   **Bucket**, **Permit object writes**, and an expiry date a year away. Put that
   date in your calendar: uploads stop when it passes.
3. Copy the URL. It is shown once. It ends with `/o/`.

On the server, open `.env` with `nano .env`, paste the URL after
`BACKUP_UPLOAD_URL=`, save with Ctrl+O and Enter, and leave with Ctrl+X. Then:

```bash
./backup.sh
(crontab -l 2>/dev/null; echo "30 20 * * * $PWD/backup.sh >> $HOME/backup.log 2>&1") | crontab -
```

`backup.sh` must say *saved and uploaded*, and the file must appear in the
bucket. It then runs every night at 20:30 UTC (02:00 in India) and keeps 7 days.

Once a week, also save a copy outside Oracle. On your own computer:

```bash
scp -i ~/.ssh/oracle-flowsight.key "ubuntu@YOUR_SERVER_IP:flowsight/deploy/oracle/backups/*.dump" .
```

These files hold everyone's financial data. Keep them private.

To restore one: `./restore.sh backups/Mon.dump`, then `docker compose up -d`.

## 10. Finish

1. Add `https://flowsight-api.duckdns.org/actuator/health` to
   <https://uptimerobot.com>, every 5 minutes, so you hear about problems first.
2. Leave Render suspended and Neon untouched for two weeks. If all is well,
   delete the Render service, then the Neon project.

## Looking after it

| Task | Command, in `~/flowsight/deploy/oracle` |
|---|---|
| Install a new version | `git pull && docker compose up -d --build` |
| Update Caddy and Postgres, monthly | `docker compose pull --ignore-buildable && docker compose up -d` |
| Update Ubuntu, monthly | `sudo apt update && sudo apt upgrade -y && sudo reboot` |
| See what is running | `docker compose ps` |
| Read the backend log | `docker compose logs --tail 100 backend` |
| Free disk space from old builds | `docker image prune -f && docker builder prune -f` |

Everything starts again by itself after a reboot.

Vercel deploys the website by itself when `main` changes. The server does not:
run the first command after each merge that touches `backend` or `ml-service`.

## Problems

**The health address does not load.** Check that the DuckDNS IP matches the
server, that step 3 is done, and read `docker compose logs caddy`. If the log
shows certificate timeouts, the server's own firewall may be blocking the ports:

```bash
sudo iptables -I INPUT 1 -p tcp -m multiport --dports 80,443 -j ACCEPT
docker compose restart caddy
```

If that fixed it, run `sudo netfilter-persistent save` so it survives a reboot.

**It answers 502.** The backend is still starting. Wait two minutes, then read
its log.

**The website says it cannot reach the server.** `NEXT_PUBLIC_API_URL` must
start with `https://`, and Vercel needs a redeploy after a change. `SITE_URL` in
`.env` must be exactly your website address. After editing `.env`, run
`docker compose up -d`.

**No reset email.** Run `docker compose logs backend | grep -i brevo`.

**`permission denied` from Docker.** Log out of the server and back in.
