import BackgroundEntryBuilder from "~/background/background";
import {bootSelfReload} from "~/background/update/BootSelfReload";

// first and on its own: a version that fails to start must still be replaced by the next one
bootSelfReload()
BackgroundEntryBuilder.create().start()
