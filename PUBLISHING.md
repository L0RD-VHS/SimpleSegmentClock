# Publish Simple Segment Clock with the GitHub GUI

The repository ZIP contains the source project, the signed v1.4 APK, and the complete website. The site uses only relative file links, so you can choose your own GitHub username, repository name, or custom domain.

## 1. Put the files in your repository

1. Extract the complete GitHub ZIP. Inside this edition is a folder named `simple-segment-clock-classic-red-r4`. Open `index.html` to preview the site before publishing.
2. In **GitHub Desktop → File → New Repository**, create a repository named `simple-segment-clock` in a **different parent folder**. Leave the README, Git ignore and license options unset. If you already have the intended repository, clone or open it instead.
3. In Desktop, choose **Repository → Show in Finder** (or **Show in Explorer**). Copy the **contents** of the extracted folder into the repository. For an existing deployment, replace the previous app source, tests, documentation, both homepages and all files in `docs/`, including images and downloads; keep the repository’s own Git history and any custom-domain configuration. The top level should contain `index.html`, `app/`, `docs/`, and `settings.gradle`, not a second enclosing project folder. Include the dotfiles; on a Mac, **Command–Shift–period** toggles hidden files in Finder. Keep the repository's own `.git` folder.
4. In Desktop's **Changes** tab, review the files. Make sure the Gradle wrapper, `docs/.nojekyll` and all three files in `docs/downloads/` are present. Commit the changes to your branch (normally `main`).
5. Choose **Publish repository** for a new repo, or **Push origin** for an existing one. For a public project, clear **Keep this code private** in the publication dialog.

## 2. Turn on the website

On GitHub.com, open the repository. Select **Settings → Pages**. Under **Build and deployment**, choose **Deploy from a branch**, pick the branch you just committed (normally **main**), select **/docs**, and click **Save**. When deployment finishes, use **Visit site** on that settings page. If your repository already serves from **/(root)** you can keep that setting: the root homepage in this edition serves the same red design and points to the downloads under `docs/`. Both entry pages show a **Classic Red · v1.4** footer. The website and its downloads work without creating a GitHub Release.

## 3. Optional: publish a GitHub Release

Open **Releases → Draft a new release**. Use tag **v1.4-build6** on this commit and title the release **Simple Segment Clock 1.4 (build 6)**. If you distribute older public release files, review those assets separately; a new Pages deployment does not replace them. Drag these three files from `docs/downloads/` into the release assets:

- `SimpleSegmentClock-1.4.apk`: the signed, installable update.
- `SimpleSegmentClock-1.4-source.zip`: just the Android project, tests and build instructions.
- `SHA256SUMS.txt`: checksums for those two downloads.

Select **Publish release** when ready. The APK is already signed; uploading it does not require a signing key. GitHub's own automatic source archive contains the full repository, including the site; the app-only ZIP is a separate asset.

## Future updates

Build the next APK with the original signing identity to support in-place upgrades. Keep all real signing files outside the published repository. Refresh the app-only source ZIP and put both versioned files in `docs/downloads/`. Update the filenames and version in the website and README, then regenerate the checksum file (on macOS, run `shasum -a 256 <APK-filename> <source-ZIP-filename> > SHA256SUMS.txt` **inside** `docs/downloads/`, substituting the actual filenames). After editing the canonical `docs/index.html`, run `python3 tools/sync_pages.py` (from the project root) to refresh the root entry. Commit and push, then draft a release with a new tag.

## GitHub documentation

- [Create and publish a repository using GitHub Desktop](https://docs.github.com/en/desktop/overview/creating-your-first-repository-using-github-desktop)
- [Configure a GitHub Pages publishing source](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site)
- [Create and manage releases](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository)
