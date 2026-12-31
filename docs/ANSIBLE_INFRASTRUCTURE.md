# Ansible infrastructure

Playbooks for the worker VM (`k3s-worker`, amd64): a local VirtualBox VM with Tailscale and an optional k3s agent. DevOps tools are set up manually, not automated here.

## How to run

### Prerequisites

On the Ubuntu machine that will host the VM:

- Hardware virtualization enabled (`/dev/kvm` or `vmx`/`svm`).
- Ansible installed (`ansible-playbook`).
- VirtualBox (`VBoxManage`) and `xorriso`/`curl`. `provision-worker.yml` installs them if missing when `vm_install_host_packages=true` (default).

Create the inventory file (gitignored):

```bash
cd infra/ansible
cp inventory.ini.example inventory.ini
# edit inventory.ini if needed
```

### 1. Create the worker VM

```bash
ansible-playbook -i inventory.ini provision-worker.yml
```

With an ISO already on disk:

```bash
ansible-playbook -i inventory.ini provision-worker.yml \
  -e "vm_iso_path=$HOME/.cache/ansible-vm/ubuntu-24.04.3-live-server-amd64.iso"
```

Otherwise the playbook downloads Ubuntu 24.04.3 Server to `~/.cache/ansible-vm/` and verifies its SHA-256 checksum.

The play pauses and prints a Tailscale login URL:

```
Open this URL in a browser to authorize the worker VM: https://login.tailscale.com/a/...
Approve the Tailscale login in your browser, then press Enter to continue
```

Approve it in a browser, press Enter, and the play continues. Without `k3s_url`/`k3s_token` the k3s join is skipped.

### 2. Join an existing k3s server (optional)

Use the server's Tailscale IP and its node token:

```bash
ansible-playbook -i inventory.ini provision-worker.yml \
  -e k3s_url=https://<server-tailscale-ip>:6443 \
  -e 'k3s_token=<server-node-token>'
```

Get them from the k3s server:

```bash
tailscale ip -4
sudo cat /var/lib/rancher/k3s/server/node-token
```

### 3. Run only specific steps (tags)

Available tags: `k3s`, `tailscale`, `worker`.

```bash
# k3s agent only, against the existing k3s-worker from inventory (skips VM provisioning)
ansible-playbook -i inventory.ini provision-worker.yml \
  -e k3s_url=https://<server-tailscale-ip>:6443 \
  -e 'k3s_token=<server-node-token>' \
  --tags k3s

# Tailscale only
ansible-playbook -i inventory.ini provision-worker.yml --tags tailscale

# Wait for cloud-init only
ansible-playbook -i inventory.ini provision-worker.yml --tags worker
```

Other useful flags:

```bash
# List task names and tags
ansible-playbook -i inventory.ini provision-worker.yml --list-tasks

# Start at a named task (tasks are statically imported; earlier registered vars may be missing)
ansible-playbook -i inventory.ini provision-worker.yml --start-at-task="Install the k3s agent"

# Confirm each task interactively
ansible-playbook -i inventory.ini provision-worker.yml --step

# Limit to one inventory host
ansible-playbook -i inventory.ini provision-worker.yml --limit k3s-worker --tags k3s
```

### 4. SSH into the VM

```bash
ssh -i ~/.ssh/k3s-worker.key -p 2222 worker@127.0.0.1
```

### 5. Retire the old host node

```bash
ansible-playbook -i inventory.ini retire-host-worker.yml -K
```

This stops/disables `k3s-agent` on the local host, runs `/usr/local/bin/k3s-agent-uninstall.sh` if present, and leaves local Tailscale running unless `-e retire_host_tailscale_down=true` is passed. `-K` is needed because local `sudo` requires your password.

### 6. Deploy services to k3s

`deploy.yml` runs against the `cloud` inventory group (`devops-lab`) and calls `kubectl` there. It applies the manifests in `infra/k8s/`, swaps the image tag, waits for each rollout, and attempts a rollback on failure.

```bash
ansible-playbook -i inventory.ini deploy.yml \
  -e '{"image_tag":"v1","services":["user-service","frontend"]}'
```

Images must be pushed to GHCR and include `linux/amd64` for `k3s-worker`. Full build, push, verification, and troubleshooting commands are in [RUN_COMMANDS.md](RUN_COMMANDS.md#kubernetes-deployment-k3s).

## Files

| File | Purpose |
| --- | --- |
| `provision-worker.yml` | Creates the VirtualBox worker VM, autoinstalls Ubuntu, installs Tailscale, logs in interactively, and optionally joins k3s. |
| `deploy.yml` | Applies `infra/k8s/*.yaml` to k3s on the `cloud` host, waits for rollouts, and rolls back on failure. |
| `retire-host-worker.yml` | Removes `k3s-agent` from the local host. |
| `tasks/tailscale.yml` | Tailscale repository/package install and optional interactive login. |
| `tasks/k3s-agent.yml` | Worker join logic: swap off, k3s agent install, service active wait. |
| `templates/user-data.j2` | Cloud-init autoinstall config for the VM. |
| `templates/meta-data.j2` | Cloud-init NoCloud metadata (instance id + hostname). |
| `vars/worker-vm.yml` | Defaults for the VM (name, CPU, RAM, disk, ISO, key paths, k3s version). |
| `inventory.ini.example` | Template inventory committed to git. |
| `inventory.ini` | Real inventory (gitignored): worker connection. |

## Configuration variables

Defaults are in `vars/worker-vm.yml`. Override with `-e key=value` or edit the file.

| Variable | Default | Meaning |
| --- | --- | --- |
| `vm_name` | `k3s-worker` | VirtualBox VM name. |
| `vm_hostname` | `k3s-worker` | Guest hostname and Kubernetes node name. |
| `vm_user` | `worker` | Guest user created by autoinstall. |
| `vm_user_password` | `ubuntu` | Console password (hashed into `user-data`). SSH key auth is used by Ansible. |
| `vm_cpus` | `2` | vCPUs. |
| `vm_memory_mb` | `2048` | RAM in MB. |
| `vm_disk_mb` | `20480` | Dynamic VDI size in MB. |
| `vm_ssh_port` | `2222` | Host loopback port forwarded to guest SSH (`127.0.0.1:2222 -> 22`). |
| `vm_basefolder` | `~/VirtualBox VMs` | Where the VM directory is created. |
| `vm_ssh_key_path` | `~/.ssh/k3s-worker.key` | Dedicated keypair generated by the playbook. |
| `vm_iso_path` | `~/.cache/ansible-vm/ubuntu-24.04.3-live-server-amd64.iso` | Local ISO path. |
| `vm_iso_url` | Ubuntu 24.04.3 live-server URL | Downloaded only if `vm_iso_path` does not exist. |
| `vm_iso_checksum` | `sha256:...` | Checksum used for downloads; empty disables checking. |
| `vm_install_host_packages` | `true` | Install `virtualbox`, kernel headers, `xorriso`, `curl` on the host if missing. |
| `vm_boot_timeout` | `1800` | Seconds to wait for SSH after starting the VM. |
| `k3s_version` | `v1.37.4+k3s1` | Must match the k3s server version. |

Examples:

```bash
# Smaller VM / different SSH port
ansible-playbook -i inventory.ini provision-worker.yml \
  -e vm_memory_mb=1536 -e vm_cpus=1 -e vm_ssh_port=2224

# Different VM name (remember to update inventory / nodeSelector)
ansible-playbook -i inventory.ini provision-worker.yml \
  -e vm_name=travel-worker -e vm_hostname=travel-worker
```

## How it works

### Play 1: host-side provisioning (`hosts: localhost`)

1. **Host checks** — verifies `VBoxManage`, `xorriso`, and `curl`; optionally installs `virtualbox`, `linux-headers-$(uname -r)`, `xorriso`, `curl`, `ca-certificates`.
2. **SSH key** — generates `~/.ssh/k3s-worker.key` (`ed25519`, no passphrase) with `ssh-keygen`, only if missing. The public key is injected into the guest.
3. **ISO** — uses `vm_iso_path` if present; otherwise downloads `vm_iso_url` with `get_url` and checksum.
4. **Cloud-init seed** — renders `user-data` and `meta-data` into the VM directory and builds `seed.iso` with `xorriso`, volume label `CIDATA`. This is a NoCloud datasource.
5. **VirtualBox VM** — creates the VDI, VM, hardware settings, SATA disk, two IDE DVD drives (Ubuntu ISO + seed ISO), NAT with `ssh` port forwarding, and boot order `disk` then `dvd`.
6. **Boot** — starts the VM headless and waits for the forwarded SSH port. Boot order `disk,dvd` means the empty disk falls through to the installer on first boot; after installation reboots, the disk boots first so the installer is not re-entered.
7. **Inventory** — adds `k3s-worker` to the in-memory `worker_vm` group pointing at `127.0.0.1:{{ vm_ssh_port }}` with the generated key.

### Guest autoinstall

Ubuntu Server detects the `CIDATA` seed ISO and runs the autoinstall in `templates/user-data.j2`:

- creates `vm_user` with a hashed password,
- installs OpenSSH and authorizes only the generated public key (`allow-pw: false`),
- adds a passwordless sudoers rule for Ansible (`/etc/sudoers.d/90-ansible-user`),
- installs `curl` and `ca-certificates`.

### Play 2: worker configuration (`hosts: worker_vm:k8s`)

Play 2 targets `worker_vm:k8s` so it still works with `--tags k3s` against the `k3s-worker` entry in `inventory.ini` without running Play 1.

1. Waits for `cloud-init status --wait` (`worker` tag).
2. Installs Tailscale from the official Ubuntu repository (`tailscale` tag).
3. If not already logged in, starts `tailscale up --hostname k3s-worker` in the background, prints the login URL, pauses for browser approval, and waits until `tailscale ip -4` succeeds.
4. Disables swap (`swapoff -a` and comments swap entries in `/etc/fstab`) because kubelet expects swap off (`k3s` tag).
5. Requires `k3s_url` and `k3s_token` (passed with `-e` or set in inventory).
6. Downloads `https://get.k3s.io` and installs the agent with:
   - `K3S_URL={{ k3s_url }}`
   - `K3S_TOKEN={{ k3s_token }}`
   - `INSTALL_K3S_VERSION={{ k3s_version }}`
   - `INSTALL_K3S_EXEC="agent --node-ip <vm-tailscale-ip> --flannel-iface tailscale0"`
7. Waits until the local `k3s-agent` service reports `active`.

## Important concepts

### Tailscale as the cluster network

Tailscale gives each node a stable private `100.x.y.z` address reachable without opening public ports. k3s is configured with:

- worker: `--node-ip <worker-tailscale-ip>`, `--flannel-iface tailscale0`

All k3s API and pod traffic between nodes uses the Tailscale interface. The VirtualBox NAT SSH forward is only for Ansible to reach the guest from the host loopback; it is not used by Kubernetes.

### Why a VM instead of running k3s on the host

The host PC is a workstation: sleeping/rebooting it, installing Docker/Python/Java, or changing its network directly affects the node. A dedicated VM isolates the node, can be recreated from Ansible, and keeps host state clean. The VM still runs on the host's hardware; it is not a replacement for a second physical server.

### Cloud-init NoCloud + autoinstall

`user-data` contains an `autoinstall:` section. `meta-data` provides instance id and hostname. `xorriso` packs them into an ISO with label `CIDATA`; Ubuntu's cloud-init reads it as a NoCloud datasource and hands the config to the live-server installer. No interactive installer steps are needed.

### Idempotency

- SSH key, ISO, VM disk, VM registration, and seed ISO are created only when missing.
- Re-running `provision-worker.yml` on an existing VM skips creation, starts it if it is stopped, waits for SSH, then re-runs Tailscale/k3s tasks (which are guarded by existing state / `creates`).
- To rebuild a VM from scratch, remove it manually:
  ```bash
  VBoxManage controlvm k3s-worker poweroff
  VBoxManage unregistervm k3s-worker --delete
  ```
  Then run `provision-worker.yml` again. If the old node was joined to k3s, remove it on the server with `sudo k3s kubectl delete node k3s-worker`.

### k3s agent without Docker

k3s bundles `containerd`, `kubectl`, `crictl`, and `ctr`; the worker does not need Docker. The agent version is pinned to `k3s_version` because k3s requires server and agent versions to be compatible.

### Secrets and repository safety

- `inventory.ini` is gitignored and holds the worker connection details.
- `inventory.ini.example` only has placeholders.
- `~/.ssh/k3s-worker.key` and `~/.ssh/k3s-worker.key.pub` are local runtime artifacts; never commit them.
- The cloud-init seed ISO contains the hashed console password and the VM public key; it lives in the VM folder and is not in the repository.
- The k3s agent install task is `no_log: true`; pass `k3s_token` via inventory or `-e` instead of committing it.
- Tailscale uses interactive browser login, so no Tailscale auth key is stored in Ansible.

## Troubleshooting

### `REMOTE HOST IDENTIFICATION HAS CHANGED` / host key changed

The VM was recreated, so its SSH host key changed while `known_hosts` still has the old one. Remove the old entries:

```bash
ssh-keygen -f "$HOME/.ssh/known_hosts" -R '[localhost]:2222'
ssh-keygen -f "$HOME/.ssh/known_hosts" -R '[127.0.0.1]:2222'
```

Then retry the SSH/Ansible command.

### `VBoxManage` not available / permission denied

Install VirtualBox and kernel headers, then reboot or load the module:

```bash
sudo apt update
sudo apt install virtualbox "linux-headers-$(uname -r)"
sudo modprobe vboxdrv
```

Make sure your user is in the `vboxusers` group and re-login:

```bash
sudo usermod -aG vboxusers "$USER"
```

### VM never answers on port 2222

```bash
VBoxManage showvminfo k3s-worker --machinereadable | grep -E 'VMState|Forwarding'
```

Check the VM's install console by starting it without `--type headless` in a desktop session, or inspect the VM directory (`~/VirtualBox VMs/k3s-worker/`). If autoinstall failed, the seed ISO or ISO version may be incompatible; try the Ubuntu 24.04.3 default ISO.

### Tailscale login URL does not appear

Re-run the playbook; it prints the URL again. Or SSH into the VM and run it manually:

```bash
ssh -i ~/.ssh/k3s-worker.key -p 2222 worker@127.0.0.1
sudo tailscale up --hostname k3s-worker
```

### `k3s-agent` not active / node not Ready

On the VM:

```bash
sudo journalctl -u k3s-agent -f
sudo tailscale status
```

On the k3s server:

```bash
sudo k3s kubectl get nodes -o wide
sudo k3s kubectl describe node k3s-worker
```

Common causes: k3s server not reachable over Tailscale, token mismatch, swap still enabled, or k3s version mismatch.

### Port 2222 already in use

Pick another host port:

```bash
ansible-playbook -i inventory.ini provision-worker.yml -e vm_ssh_port=2224
```

Update `inventory.ini` to match if you run `--tags k3s`/`--tags tailscale` against the existing VM.

### Local host `sudo` password prompt

`retire-host-worker.yml` runs local tasks with `become: true`. Run it with `-K`:

```bash
ansible-playbook -i inventory.ini retire-host-worker.yml -K
```
