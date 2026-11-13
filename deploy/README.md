# Deploying Finora

There are two ways to run Finora:

- **On this PC with Cloudflare Tunnel:** free and running today. The app works only while the PC is on.
- **On an Oracle Cloud Always Free VM:** online all the time. See "Oracle Cloud" below.

Both use the same containers and the same app build script.

## On this PC with Cloudflare Tunnel

This runs its own PostgreSQL and MongoDB in Docker, separate from the development databases used with IntelliJ. No ports are opened on the PC: the `cloudflared` container connects out to Cloudflare, and Cloudflare serves HTTPS.

```powershell
cd C:\Users\satvi\Documents\mark1\deploy
.\run-on-pc.ps1          # start or update; prints the public https address
.\run-on-pc.ps1 -Stop    # stop; data stays in the Docker volumes
.\backup.ps1             # dump both databases into deploy\backups (kept 14 days)
```

- **First run:** creates `deploy\.env` with new secrets and copies it to `C:\Users\satvi\.finora\pc-server.env`. Keep that copy safe.
- **Build the app** for the printed address: `..\frontend\android\make-release.ps1 -ApiUrl <address>`.
- **Keep it running:** turn on Docker Desktop's **Start when you sign in**, and stop Windows from sleeping while plugged in. The containers restart on their own when Docker starts.
- **Daily backups:** in Task Scheduler, create a daily task that runs `powershell.exe -ExecutionPolicy Bypass -File C:\Users\satvi\Documents\mark1\deploy\backup.ps1`.

### Quick tunnel or fixed address

With no `TUNNEL_TOKEN` in `.env`, a free **quick tunnel** gives a random `https://<words>.trycloudflare.com` address. It needs no account, but **the address changes whenever the tunnel restarts**, for example after a reboot. The app then has to be rebuilt and reinstalled, so use it only for testing.

For a **fixed address**:

1. Add a domain to a free Cloudflare account.
2. In **Zero Trust → Networks → Tunnels → Create a tunnel** (type Cloudflared):
   - Copy the token.
   - Add a public hostname such as `api.yourdomain.in`, with service `HTTP` and URL `caddy:80`.
3. In `deploy\.env`, set:
   - `TUNNEL_TOKEN=<token>`
   - `TUNNEL_URL=https://api.yourdomain.in/`
4. Run `.\run-on-pc.ps1` again, then build the app once for that address.

## Oracle Cloud

Everything runs on one free ARM VM, using Docker Compose:

| Service | What it does | Reachable from the internet |
|---|---|---|
| `caddy` | HTTPS with automatic Let's Encrypt certificates; forwards requests to the backend | Ports 80 and 443 |
| `backend` | The Spring Boot API, built from `../backend` | No, only through Caddy |
| `postgres` | Users, KYC, profiles, bills, consents | No |
| `mongo` | Optional Form 16 training copies | No |

Cost: ₹0 a month on Always Free, plus a domain if you want your own name.

## 1. Create the server (once)

1. Sign up at <https://www.oracle.com/cloud/free/>.
   - Choose **India South (Hyderabad)** or **India West (Mumbai)** as the home region. Always Free resources exist only in the home region, and it cannot be changed later.
   - A card is needed for verification; it is not charged for Always Free resources.
2. Open **Compute → Instances → Create instance**:
   - **Image:** Canonical Ubuntu 24.04.
   - **Shape:** Ampere `VM.Standard.A1.Flex` with 2 OCPUs and 12 GB of memory. Always Free allows up to 4 OCPUs and 24 GB in total.
   - **SSH keys:** choose **Generate a key pair** and download the private key, for example to `C:\Users\satvi\.ssh\oracle.key`.
   - **Networking:** keep **Assign a public IPv4 address** on.
   - If you see "Out of capacity", try another availability domain or try again later.
3. Open the web ports: **Networking → Virtual cloud networks → your VCN → the subnet → Default Security List → Add Ingress Rules**:
   - Source `0.0.0.0/0`, TCP, destination port `80`.
   - Source `0.0.0.0/0`, TCP, destination port `443`.
4. Optional but recommended: upgrade the account to **Pay As You Go**. Always Free resources stay free, but Oracle stops reclaiming VMs it considers idle. Set a budget alert of ₹100 so any accidental paid resource is noticed.

## 2. Choose the address

The app needs an HTTPS address for the server:

- **Own domain** (about ₹800 a year): add a DNS `A` record such as `api.yourdomain.in` pointing to the VM's public IP.
- **Free, no domain:** use `<public-ip-with-dashes>.sslip.io`, for example `152-67-1-2.sslip.io` for IP `152.67.1.2`. It resolves to the IP automatically and works with Let's Encrypt. If the IP ever changes, the address changes too, and the app must be rebuilt.

## 3. Install Finora on the server (once)

From Windows, in `C:\Users\satvi\Documents\mark1\deploy`:

```powershell
.\upload.ps1 -Server ubuntu@<public-ip> -Key C:\Users\satvi\.ssh\oracle.key -CopyOnly
ssh -i C:\Users\satvi\.ssh\oracle.key ubuntu@<public-ip>
```

On the server:

```bash
~/finora/deploy/setup-server.sh
exit
```

Log in again, so that the docker group applies, then run:

```bash
cd ~/finora/deploy
./init-env.sh <your-address>          # e.g. api.yourdomain.in or 152-67-1-2.sslip.io
docker compose up -d --build          # the first build takes 5 to 10 minutes
docker compose ps
```

Back up the generated secrets to your PC, and also to a password manager:

```powershell
scp -i C:\Users\satvi\.ssh\oracle.key ubuntu@<public-ip>:finora/deploy/.env C:\Users\satvi\.finora\server.env
```

`MARK1_PII_KEY` in that file decrypts every stored PAN. If it is lost, those PANs cannot be recovered, even from backups.

Check: <https://your-address/actuator/health> should show `{"status":"UP"}`.

The server starts with empty databases. Accounts on your PC stay on your PC.

## 4. Daily backups

On the server:

```bash
crontab -e
# add this line:
30 2 * * * /home/ubuntu/finora/deploy/backup.sh >> /home/ubuntu/finora/backup.log 2>&1
```

Backups are kept for 14 days in `~/finora/deploy/backups`. They live on the same VM, so copy them off now and then:

```powershell
scp -i C:\Users\satvi\.ssh\oracle.key -r ubuntu@<public-ip>:finora/deploy/backups C:\Users\satvi\.finora\
```

Restore PostgreSQL from a dump:

```bash
docker compose exec -T postgres pg_restore -U finora -d finora --clean < backups/postgres-<stamp>.dump
```

## 5. Admin token

```bash
cd ~/finora/deploy
docker compose run --rm backend --mark1.admin.issue-token=true --spring.main.web-application-type=none --spring.main.banner-mode=off --logging.level.root=WARN
```

To revoke every admin token, change `MARK1_ADMIN_TOKEN_ID` in `.env` and run `docker compose up -d`.

## 6. Shipping backend updates

On Windows, run the tests (`cd backend; .\mvnw.cmd test`), then:

```powershell
cd C:\Users\satvi\Documents\mark1\deploy
.\upload.ps1 -Server ubuntu@<public-ip> -Key C:\Users\satvi\.ssh\oracle.key
```

The script rebuilds and restarts the backend. Database migrations (Flyway) run on startup. Data in the volumes is kept.

Useful commands on the server:

- `docker compose logs -f backend`: live logs.
- `docker compose restart backend`: restart only the backend.
- `docker compose down`: stop everything. Data stays. Never add `-v`, which deletes the data volumes.

## 7. The app

From `frontend/android`:

```powershell
.\make-release.ps1 -ApiUrl https://<your-address>/ -VersionCode 1 -VersionName 0.1.0
```

- **First run:** creates the upload key in `C:\Users\satvi\.finora`. Back up that folder.
- **Output:** `frontend/android/release/`.
  - `Finora-0.1.0.apk`: share it directly. People need to allow "Install unknown apps".
  - `Finora-0.1.0.aab`: upload it to Google Play.
- **Each later release:** raise `-VersionCode`.

### Google Play

1. Create a developer account at <https://play.google.com/console>. It costs $25, once.
2. Create the app and turn on **Play App Signing**. This is the default; Google then holds the final signing key, and a lost upload key can be reset.
3. Fill in the store listing and a **privacy policy URL**.
4. Complete the **Data safety** form. Declare: name, date of birth, phone, address, PAN (encrypted), financial info (income, deductions), and optionally the Form 16 copies. All are sent over HTTPS, and users can delete their account in the app.
5. New personal developer accounts must run a **closed test** with at least 12 testers for 14 days before applying for production.
