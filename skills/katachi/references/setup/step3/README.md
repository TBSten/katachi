## 3. Write the architecture { } definition

**This is a step where you make the judgment calls.** Write the `architecture { }` definition from what the user told you and what you found in step 1. It says two things: where every kind of file goes (`layout { }`), and what a file of each kind may contain (constraints).

**Choose the way by the size of the project:**

| | Up to about 150 source files: in one pass | More: one section after the other |
|---|---|---|
| Read | 3-1, 3-2, 3-4 and [add-a-constraint.md](../../add-and-update/add-a-constraint.md) before you write (one or two at a time: together they are too long for one read) | Each section when you reach it |
| Write | The split files, each Role with its layout **and** its constraints | 3-2: only where files go. 3-3: tidy it up. 3-4: the constraints |
| Run | Once until it compiles, into `build/katachi/test-before.log`. Placement mistakes show as `[Unexpected…]`, findings of a rule as `[UnsatisfiedFileConstraint]` | After each section, and compare the logs as the section says |
| Then | Go down the checklist of 3-3 and run `katachi lint` once; then one probe run for everything (3-4, part 3). **What 3-3 and 3-4 say about comparing two logs does not apply** | As the sections say |
| Done | `3-1` to `3-4` | One by one |

**Either way the constraints are part of this step.** A definition without them only knows where files are. If you stop before 3-4 is done, the setup is unfinished, and the final message says so (6, "If an item of steps 0 to 5 is not done").
