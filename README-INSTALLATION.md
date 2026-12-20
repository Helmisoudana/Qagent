# QAgent CLI — Linux installation

These files add a Bash CLI around the existing QAgent Spring Boot REST API. They do not modify the hexagonal Java architecture.

## 1. Copy files into the repository

From the QAgent repository root, copy `bin/`, `cli/`, `install.sh` and the two `demo/init-*.sh` files into the same paths.

## 2. Configure Groq

Create `qagent-secrets.properties` at the repository root (it is already ignored by the repository `.gitignore`):

```properties
qagent.openai.api-key=YOUR_GROQ_API_KEY
```

Alternatively, export the environment variable:

```bash
export QAGENT_OPENAI_APIKEY='YOUR_GROQ_API_KEY'
```

Do not commit either credential.

## 3. Install the command

```bash
chmod +x install.sh
./install.sh
source ~/.bashrc
```

If you use zsh, run `source ~/.zshrc` instead.

## 4. Run diagnostics and the demo

```bash
qagent doctor
qagent
```

Choose `Explore demo projects`, then `Shopping Cart`, then SINGLE or MULTI.

Or launch directly:

```bash
qagent demo panier
qagent demo banque
```

The CLI creates a fresh Git repository under `~/.qagent/demos/` for each run. It never overwrites an existing demo directory.

## 5. Analyze your own Maven Git project

```bash
qagent run /absolute/path/to/project --mode MULTI
qagent run /absolute/path/to/project --mode SINGLE --integration
```

The target must be a Git repository and contain a `pom.xml`.

## 6. Reports and server

```bash
qagent reports
qagent stop
```

The generated reports remain in the existing `qagent-output/` directory. Server logs are written to `qagent-cli.log`.

## Notes

- Groq is enabled through the existing Spring profile `groq`.
- The CLI uses the existing `/api/v1/qagent/generate` endpoint and response fields.
- The CLI does not claim agent-by-agent live progress: the current API returns a completed JSON response, not a streaming event feed. The terminal shows real results after the request finishes.
- Do not expose confidential source code to Groq without authorization: the existing Groq adapter sends analyzed source context to the hosted API.
