# Contributing to Spheres Of Influence For Towny

Thanks for your interest in helping out! Bug reports, suggestions and pull requests are all welcome.

## 🐛 Reporting bugs
Please [open a bug report](https://github.com/GooseWareMC/SpheresOfInfluenceForTowny/issues/new?template=bug_report.yml) and fill in the form. The most useful reports include:
* The plugin, Towny and server versions.
* Steps to reproduce the problem.
* Any errors from the server console.

Please check the [existing issues](https://github.com/GooseWareMC/SpheresOfInfluenceForTowny/issues) first, in case it has already been reported.

## 💡 Suggesting features
Please [open a suggestion](https://github.com/GooseWareMC/SpheresOfInfluenceForTowny/issues/new?template=suggestion.yml). Explaining the problem on your server that the suggestion would solve helps a lot, as there may be more than one way to solve it.

## 🛠️ Building
You will need JDK 17 or newer and [Maven](https://maven.apache.org/).

```
mvn package
```

This builds the plugin and runs the tests. The jar is written to `target/SpheresOfInfluenceForTowny-<version>.jar`.

## 🔀 Pull requests
1. For anything bigger than a small fix, please open an issue first, so the idea can be discussed before you spend time on it.
2. Fork the repository and create a branch for your change.
3. Keep changes focused: one fix or feature per pull request.
4. Add or update tests where it makes sense. The influence calculation and config reading are covered by unit tests in `src/test`.
5. If you change behaviour or settings, update the README and the comments in `config.yml` to match.
6. Make sure `mvn package` builds and all tests pass.

### Code style
Follow the style of the existing code: tabs for indentation, and comments explaining *why* rather than *what*.

## 📜 Licence
By contributing, you agree that your contributions will be licensed under the [GNU General Public License v3.0](LICENSE), the same licence as the rest of the project.
