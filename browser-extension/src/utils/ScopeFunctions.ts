export function run<R>(block:()=>R):R{
    return block()
}
export function also<T>(
    item:T,
    block:(item: T)=>void
):T{
    block(item)
    return item
}
