# Ansible infrastructure

Playbooks for the Travel DevOps stack:

- **Oracle Cloud controller** (`oracle-cloud`, arm64): k3s server, Jenkins, SonarQube, Vault.
- **Worker node** (`k3s-worker`, amd64): a local VirtualBox VM joined to the k3s cluster over Tailscale.

Everything in this directory is portable across Ubuntu hosts. Machine-specific values live in `inventory.ini` (gitignored) and can be overridden with `-e`.

## Files

| File | Purpose |
| --- | --- |
| `cloud.yml` | Installs k3s server on the cloud controller. |
| `tailscale.yml` | Installs Tailscale on the `cloud` and `k8s` groups. |
| `cluster.yml` | Configures the controller (`node-ip` / `flannel-iface`) and joins `k8s` workers as k3s agents. |
| `devops.yml` | Deploys the Docker stack on the controller (Vault, Jenkins, SonarQube, Sonar PostgreSQL). |
| `provision-worker.yml` | Creates the VirtualBox worker VM, autoinstalls Ubuntu, installs Tailscale, logs in interactively, and joins k3s. |
| `retire-host-worker.yml` | Drains/deletes the old `ner` node and removes `k3s-agent` from the host. |
| `tasks/tailscale.yml` | Shared Tailscale repository/package install and optional interactive login. |
| `tasks/k3s-agent.yml` | Shared worker join logic: swap off, token lookup, k3s agent install, `Ready` wait. |
| `templates/user-data.j2` | Cloud-init autoinstall config for the VM. |
| `templates/meta-data.j2` | Cloud-init NoCloud metadata (instance id + hostname). |
| `vars/worker-vm.yml` | Portable defaults for the VM (name, CPU, RAM, disk, ISO, key paths, k3s version). |
| `inventory.ini.example` | Template inventory committed to git. |
| `inventory.ini` | Real inventory (gitignored): cloud IP, SSH key, worker connection. |

## Prerequisites

On the machine that runs `provision-worker.yml`:

- Ubuntu with hardware virtualization enabled (`/dev/kvm` or `vmx`/`svm`).
- Ansible installed (`ansible-playbook`).
- VirtualBox (`VBoxManage`) and `xorriso`/`curl`. The playbook installs them if missing when `vm_install_host_packages=true` (default).
- The SSH key for `oracle-cloud` configured in `inventory.ini`.
- `oracle-cloud` already provisioned with k3s server + Tailscale, and the Tailscale network reachable.

On the cloud controller, the expected bootstrap order for a fresh server is:

```bash
cd infra/ansible

ansible-playbook -i inventory.ini cloud.yml
ansible-playbook -i inventory.ini tailscale.yml --limit oracle-cloud
# Log in Tailscale on the controller if not already done:
#   ssh -i ~/.ssh/ssh-key-2026-12-10.key ubuntu@<cloud-ip> 'sudo tailscale up'
ansible-playbook -i inventory.ini cluster.yml --limit oracle-cloud
ansible-playbook -i inventory.ini devops.yml
```

`--limit oracle-cloud` is needed before the worker VM exists so `k8s`-targeted plays do not try to reach `127.0.0.1:2222`.

## Create the worker VM

Run from `infra/ansible` on the Ubuntu machine that will host the VM:

```bash
ansible-playbook -i inventory.ini provision-worker.yml
```

To reuse an ISO that is already on disk instead of downloading one:

```bash
ansible-playbook -i inventory.ini provision-worker.yml \
  -e "vm_iso_path=$HOME/.cache/ansible-vm/ubuntu-24.04.3-live-server-amd64.iso"
```

On a different Ubuntu machine, omit `vm_iso_path`: the playbook downloads Ubuntu 24.04.3 Server to `~/.cache/ansible-vm/` and verifies its SHA-256 checksum.

The play pauses and prints a Tailscale login URL:

```
Open this URL in a browser to authorize the worker VM: https://login.tailscale.com/a/...
Approve the Tailscale login in your browser, then press Enter to continue
```

Approve it in a browser, press Enter, and the play continues: it disables swap, joins k3s using the controller's node token, and waits until `k3s-worker` is `Ready`.

Verify from the controller:

```bash
ssh -i ~/.ssh/ssh-key-2026-12-10.key ubuntu@<cloud-ip> \
  'sudo k3s kubectl get nodes -o wide'
```

Expected: `instance-20261210-1906` (arm64) and `k3s-worker` (amd64), both `Ready`.

## Retire the old host node

Only after `k3s-worker` is `Ready`:

```bash
ansible-playbook -i inventory.ini retire-host-worker.yml -K
```

This:

1. Drains and deletes node `ner` from k3s.
2. Stops/disables `k3s-agent` on the local host.
3. Runs `/usr/local/bin/k3s-agent-uninstall.sh` if present.
4. Leaves local Tailscale running by default. To also bring it down, pass `-e retire_host_tailscale_down=true`.

The old host is `hosts: localhost`; `-K` is needed because local `sudo` requires your password.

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
| `k3s_controller_host` | `oracle-cloud` | Inventory host used to fetch the node token and controller Tailscale IP. |
| `k3s_version` | `v1.37.4+k3s1` | Must match the controller's k3s version. |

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

### Play 2: worker configuration (`hosts: worker_vm`)

1. Waits for `cloud-init status --wait`.
2. Installs Tailscale from the official Ubuntu repository.
3. If not already logged in, starts `tailscale up --hostname k3s-worker` in the background, prints the login URL, pauses for browser approval, and waits until `tailscale ip -4` succeeds.
4. Disables swap (`swapoff -a` and comments swap entries in `/etc/fstab`) because kubelet expects swap off.
5. Fetches the k3s node token from `/var/lib/rancher/k3s/server/node-token` on the controller via `delegate_to` (`no_log: true`), and gets the controller's Tailscale IP.
6. Downloads `https://get.k3s.io` and installs the agent with:
   - `K3S_URL=https://<controller-tailscale-ip>:6443`
   - `K3S_TOKEN=<token>`
   - `INSTALL_K3S_VERSION={{ k3s_version }}`
   - `INSTALL_K3S_EXEC="agent --node-ip <vm-tailscale-ip> --flannel-iface tailscale0"`
7. Waits from the controller until the node reports `Ready=True`.

## Important concepts

### Tailscale as the cluster network

Both the Oracle controller and the local VM are behind NAT. Tailscale gives each node a stable private `100.x.y.z` address reachable without opening public ports. k3s is configured with:

- controller: `node-ip: <controller-tailscale-ip>`, `flannel-iface: tailscale0`
- worker: `--node-ip <worker-tailscale-ip>`, `--flannel-iface tailscale0`

All k3s API and pod traffic between nodes uses the Tailscale interface. The VirtualBox NAT SSH forward is only for Ansible to reach the guest from the host loopback; it is not used by Kubernetes.

### Why a VM instead of running k3s on the host

The host PC is a workstation: sleeping/rebooting it, installing Docker/Python/Java, or changing its network directly affects the cluster. A dedicated VM isolates the Kubernetes node, can be recreated from Ansible, and keeps the cluster topology clean (cloud controller + one worker). The VM still runs on the host's hardware; it is not a replacement for a second physical server.

### Cloud-init NoCloud + autoinstall

`user-data` contains an `autoinstall:` section. `meta-data` provides instance id and hostname. `xorriso` packs them into an ISO with label `CIDATA`; Ubuntu's cloud-init reads it as a NoCloud datasource and hands the config to the live-server installer. No interactive installer steps are needed.

### Idempotency

- SSH key, ISO, VM disk, VM registration, and seed ISO are created only when missing.
- Re-running `provision-worker.yml` on an existing VM skips creation, starts it if it is stopped, waits for SSH, then re-runs Tailscale/k3s tasks (which are guarded by existing state / `creates`).
- To rebuild a VM from scratch, remove it manually:
  ```bash
  VBoxManage controlvm k3s-worker poweroff
  VBoxManage unregistervm k3s-worker --delete
  # On the controller:
  # sudo k3s kubectl delete node k3s-worker
  ```
  Then run `provision-worker.yml` again.

### k3s agent without Docker

k3s bundles `containerd`, `kubectl`, `crictl`, and `ctr`; the worker does not need Docker. The agent version is pinned to `k3s_version` because k3s requires server and agent versions to be compatible.

### Architecture mismatch warning

The Oracle controller is **arm64**; the local VirtualBox VM is **amd64**. Images built by Jenkins on the controller default to `linux/arm64` and will not run on the amd64 worker. When deploying application images to the VM:

- build multi-arch or amd64 images with `docker buildx build --platform linux/amd64 ...`,
- make the image available to the worker (push to a registry and pull, or `docker save` + `sudo k3s ctr images import` on the VM),
- if manifests pin `nodeSelector: kubernetes.io/hostname: ner`, update it to `k3s-worker` or remove the pin.

### Secrets and repository safety

- `inventory.ini` is gitignored and holds the real cloud IP and key path.
- `inventory.ini.example` only has placeholders.
- `~/.ssh/k3s-worker.key` and `~/.ssh/k3s-worker.key.pub` are local runtime artifacts; never commit them.
- The cloud-init seed ISO contains the hashed console password and the VM public key; it lives in the VM folder and is not in the repository.
- The k3s join token is read with `no_log: true` and the agent install task is also `no_log: true`.
- Tailscale uses interactive browser login, so no Tailscale auth key is stored in Ansible.

## Troubleshooting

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

### `k3s-worker` not becoming Ready

On the VM:

```bash
sudo journalctl -u k3s-agent -f
sudo tailscale status
```

On the controller:

```bash
sudo k3s kubectl get nodes -o wide
sudo k3s kubectl describe node k3s-worker
```

Common causes: controller not reachable over Tailscale, token mismatch, swap still enabled, or k3s version mismatch.

### Port 2222 already in use

Pick another host port:

```bash
ansible-playbook -i inventory.ini provision-worker.yml -e vm_ssh_port=2224
```

Update `inventory.ini` to match if you use `cluster.yml` separately.

### Local host `sudo` password prompt

`retire-host-worker.yml` runs local tasks with `become: true`. Run it with `-K`:

```bash
ansible-playbook -i inventory.ini retire-host-worker.yml -K
```
