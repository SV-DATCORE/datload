
export function debounce(
    delay:number,
): ((fun: () => void) => void) & { cancel: () => void } {
    let lastHandle:any|null=null
    const debounced = (fun:()=>void)=>{
        if (lastHandle){
            clearTimeout(lastHandle)
        }
        lastHandle=setTimeout(fun,delay)
    }
    debounced.cancel = () => {
        if (lastHandle) {
            clearTimeout(lastHandle)
            lastHandle = null
        }
    }
    return debounced
}
