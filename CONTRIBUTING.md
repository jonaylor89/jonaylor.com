# Contributing to jonaylor.com

Thank you for your interest in contributing! This is a personal website monorepo, but contributions are welcome.

## Getting Started

### Prerequisites

- **Node.js** 22.12+
- **pnpm** 10.32.1 (managed via `packageManager` in package.json)

### Setup

```bash
# Clone the repository
git clone https://github.com/jonaylor89/jonaylor.com.git
cd jonaylor.com

# Install dependencies
pnpm install
```

## Development Workflow

### Project Structure

This is a monorepo managed with **pnpm workspaces** and **Turbo**:

- `apps/site/` - Main personal site & blog (Astro)
- `apps/redirects/` - Cloudflare Worker for domain redirects, release downloads, and Obtainium configs
- `apps/pokemon-yellow/` - Browser game backed by a Cloudflare Worker and D1
- `apps/paperclock/`, `apps/parlo/`, `apps/saintjohn/`, `apps/fuego/` - App landing sites (Astro / static)
- `apps/intheloopstudio/`, `apps/rvamusiccalendar/`, `apps/rvaremix/`, `apps/pngdb/`, `apps/bryansbirthday/` - Standalone web apps and experiments
- `packages/download-gate/` - Shared Astro component package (`@jonaylor/download-gate`)

### Commands

Run from the **root directory**:

```bash
# Development
pnpm dev                    # Start all apps in dev mode
pnpm --filter site dev      # Start only the main site

# Building
pnpm build                  # Build all apps
pnpm --filter site build    # Build only the main site

# Linting & Formatting
pnpm lint                   # Check configured apps for lint/format issues
pnpm lint:fix               # Auto-fix all fixable issues
pnpm format                 # Format configured code

# Per-app linting
pnpm --filter site lint     # Lint only the main site
pnpm --filter site lint:fix # Auto-fix main site issues

# Testing
pnpm --filter site test           # Run main site tests (Playwright)
pnpm --filter redirects test      # Run download/redirect worker tests
pnpm --filter pokemon-yellow test # Run Pokémon Yellow tests (Vitest)
```

## Code Quality

### Linting & Formatting

This project uses **[Biome](https://biomejs.dev/)** instead of ESLint/Prettier for **10-100x faster** linting and formatting.

**Before committing, always run:**

```bash
pnpm lint        # Check for issues
pnpm lint:fix    # Auto-fix issues
pnpm format      # Format code
```

### Configuration

- **Biome config**: `biome.json` (root-level, unified config)
- **Formatting style**:
  - Tabs for indentation (width: 2)
  - Double quotes for strings
  - Semicolons always
  - 100 character line width
  - ES5 trailing commas

### Rules

- **Linting**: Strict a11y, correctness, and suspicious code checks
- **Test files**: Non-null assertions and explicit `any` are allowed
- **Astro files**: Unused variables/imports are allowed (framework requirements)
- **CSS**: `!important` allowed (for overriding third-party styles)

## Making Changes

### Branch Strategy

1. Create a feature branch from `main`:
   ```bash
   git checkout -b feature/my-feature
   ```

2. Make your changes following the existing code style

3. Ensure all checks pass:
   ```bash
   pnpm lint
   pnpm build
   ```

4. Commit your changes:
   ```bash
   git add .
   git commit -m "feat: add awesome feature"
   ```

5. Push and create a pull request

### Commit Messages

Use conventional commits format:

- `feat:` - New feature
- `fix:` - Bug fix
- `docs:` - Documentation changes
- `style:` - Code style changes (formatting, etc.)
- `refactor:` - Code refactoring
- `test:` - Test additions or fixes
- `chore:` - Maintenance tasks

Examples:
```
feat(blog): add dark mode toggle
fix(linktree): correct card hover animation
docs: update contributing guide
```

## Testing

### Unit/Integration Tests

- **Playwright** E2E tests for `apps/site`:

```bash
pnpm --filter site test
pnpm --filter site test --headed
```

- **Unit tests** for `apps/redirects` and `apps/pokemon-yellow`:

```bash
pnpm --filter redirects test
pnpm --filter pokemon-yellow test
```

### Manual Testing

For visual changes on `apps/site`:

1. Start the dev server: `pnpm --filter site dev`
2. Open http://localhost:4321
3. Test in multiple browsers and devices
4. Verify dark mode support
5. Check responsive design

## Continuous Integration

All pull requests touching JS/TS apps or packages automatically run the following checks via GitHub Actions:

1. **Biome CI** - Lints and formats configured workspaces
2. **Build & Test** - Runs Astro checks, `pnpm build`, unit tests (`redirects`, `pokemon-yellow`), and Playwright E2E tests (`site`)

Native Android, Flutter, macOS, Python CLI, and Rust services each have their own path-scoped workflows under `.github/workflows/`.

You can run these checks locally before pushing:

```bash
pnpm biome ci .        # Same check that runs in CI
pnpm lint              # Check for lint issues
pnpm build             # Build all apps
```

## Pull Request Guidelines

### Before Submitting

- [ ] Lint passes: `pnpm lint`
- [ ] Build succeeds: `pnpm build`
- [ ] Tests pass (if applicable): `pnpm --filter <app> test`
- [ ] Code follows existing patterns and conventions
- [ ] Commit messages follow conventional commits
- [ ] Changes are documented (if needed)
- [ ] CI checks pass (automatically run on PR)

### PR Description Template

```markdown
## Description
Brief description of what this PR does

## Type of Change
- [ ] Bug fix
- [ ] New feature
- [ ] Breaking change
- [ ] Documentation update

## Testing
- [ ] Tested locally
- [ ] Linting passes
- [ ] Build succeeds
- [ ] Tests pass (if applicable)

## Screenshots (if applicable)
```

## Need Help?

- Check existing issues: https://github.com/jonaylor89/jonaylor.com/issues
- Review the code and follow existing patterns
- Ask questions in your PR if uncertain

## License

By contributing, you agree that your contributions will be licensed under the MIT License.
