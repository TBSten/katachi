# Module katachi-json

Checks what the JSON files of a role hold. `jsonFileContent { }` writes the shape of a file the way
the file is written (deny by default, like `ktFileContent { }`), and `jsonFileSchema(...)` holds
the files to a JSON Schema given as a value, a project relative path or a URL that is fetched at
every check.

# Package me.tbsten.katachi.json

`jsonFileContent { }` and `jsonFileSchema(...)`. Experimental (`@ExperimentalKatachiApi`): its
shape can still change between releases.
