## 5. Review the checklist

```sh
python3 <skill>/scripts/checklist.py <workdir>/check-list.html left
```

It lists what is not filled in or not done yet: the items of steps 0 to 4, the keys of `meta` and `overview`, `architecture`, `modules`, `directoryTree`, the required fields of every Role, and every rule in `allowed` / `forbidden` that does not say how it is checked (3-4). Without Python 3, go through the JSON of both blocks and check each of these yourself. `5-1` and `5-2` are in the list because you are doing them now.

One thing it cannot see: every Role whose layout is a wildcard without a name pattern has at least one entry with `by` other than `none` (no catch-all Role).

Anything left means you either forgot to investigate it or forgot to record it. Fill it in and go through the list again. Also look at the steps that carry a `warning`: each says what you left as it is and why, and step 6 reports it. A warning that says a section was skipped means going back to that section now.

Once nothing is left, mark `5-1` and `5-2` done.
