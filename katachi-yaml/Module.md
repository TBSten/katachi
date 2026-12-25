# Module katachi-yaml

Checks what the YAML files of a role hold. `yamlFileContent { }` writes the shape of a file the way
the file is written (deny by default, like `ktFileContent { }`), and `yamlFileSchema(...)` holds the
files to a JSON Schema given as a value, a project relative path or a URL that is fetched at every
check.

# Package me.tbsten.katachi.yaml

`yamlFileContent { }` and `yamlFileSchema(...)`. Experimental (`@ExperimentalKatachiApi`): its
shape can still change between releases.
