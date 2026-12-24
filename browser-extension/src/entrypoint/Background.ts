import BackgroundEntryBuilder from "~/background/background";
import {bootSelfReload} from "~/background/update/BootSelfReload";
import {bootStoreHandover} from "~/background/update/StoreHandover";

// first and on its own: a version that fails to start must still be replaced by the next one
bootSelfReload()
// before anything slow: the browser wakes the extension up to give it this message
bootStoreHandover()
BackgroundEntryBuilder.create().start()
