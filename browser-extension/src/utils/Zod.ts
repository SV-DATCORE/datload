// Minimal zero-eval schema validators to keep runtime code generation out of extension bundles.

export type SafeParseResult<T> =
    | { success: true; data: T }
    | { success: false; data?: undefined; error: Error }

export interface Schema<T> {
    readonly _output?: T
    parse(input: unknown): T
    safeParse(input: unknown): SafeParseResult<T>
    nullable(): Schema<T | null>
    catch(fallback: T | (() => T)): Schema<T>
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
type Infer<S extends Schema<any>> = S extends Schema<infer T> ? T : never
export type {Infer as infer}

type Shape = Record<string, Schema<any>>
type ShapeOutput<S extends Shape> = { [K in keyof S]: Infer<S[K]> }

function fail(message: string): SafeParseResult<never> {
    return {success: false, error: new Error(message)}
}

function isPlainRecord(value: unknown): value is Record<string, unknown> {
    return typeof value === "object" && value !== null && !Array.isArray(value)
}

function cloneFallback<T>(value: T): T {
    return (Array.isArray(value) ? [...value] : value) as T
}

function makeSchema<T>(validate: (input: unknown) => SafeParseResult<T>): Schema<T> {
    const schema: Schema<T> = {
        safeParse: validate,
        parse(input: unknown): T {
            const result = validate(input)
            if (!result.success) {
                throw result.error
            }
            return result.data
        },
        nullable(): Schema<T | null> {
            return makeSchema<T | null>(input => (input === null ? {success: true, data: null} : validate(input)))
        },
        catch(fallback: T | (() => T)): Schema<T> {
            return makeSchema<T>(input => {
                const result = validate(input)
                if (result.success) {
                    return result
                }
                const value = typeof fallback === "function" ? (fallback as () => T)() : cloneFallback(fallback)
                return {success: true, data: value}
            })
        },
    }
    return schema
}

export interface StringSchema extends Schema<string> {
    max(length: number): StringSchema
}

export function string(): StringSchema {
    const build = (maxLength?: number): StringSchema => {
        const base = makeSchema<string>(input => {
            if (typeof input !== "string") {
                return fail("Expected string")
            }
            if (maxLength !== undefined && input.length > maxLength) {
                return fail(`String exceeds max length ${maxLength}`)
            }
            return {success: true, data: input}
        })
        return {
            ...base,
            max: (length: number) => build(maxLength === undefined ? length : Math.min(maxLength, length)),
        }
    }
    return build()
}

export function boolean(): Schema<boolean> {
    return makeSchema<boolean>(input => (typeof input === "boolean" ? {success: true, data: input} : fail("Expected boolean")))
}

export function number(): Schema<number> {
    return makeSchema<number>(input => (
        typeof input === "number" && Number.isFinite(input) ? {success: true, data: input} : fail("Expected finite number")
    ))
}

export interface IntSchema extends Schema<number> {
    min(value: number): IntSchema
    max(value: number): IntSchema
}

export function int(): IntSchema {
    const build = (minValue?: number, maxValue?: number): IntSchema => {
        const base = makeSchema<number>(input => {
            if (typeof input !== "number" || !Number.isSafeInteger(input)) {
                return fail("Expected integer")
            }
            if (minValue !== undefined && input < minValue) {
                return fail(`Integer below min ${minValue}`)
            }
            if (maxValue !== undefined && input > maxValue) {
                return fail(`Integer above max ${maxValue}`)
            }
            return {success: true, data: input}
        })
        return {
            ...base,
            min: (value: number) => build(minValue === undefined ? value : Math.max(minValue, value), maxValue),
            max: (value: number) => build(minValue, maxValue === undefined ? value : Math.min(maxValue, value)),
        }
    }
    return build()
}

export function literal<const T extends string | number | boolean>(expected: T): Schema<T> {
    return makeSchema<T>(input => (input === expected ? {success: true, data: expected} : fail("Expected literal")))
}

export function array<T>(item: Schema<T>): Schema<T[]> {
    return makeSchema<T[]>(input => {
        if (!Array.isArray(input)) {
            return fail("Expected array")
        }
        const parsed: T[] = []
        for (const element of input) {
            const result = item.safeParse(element)
            if (!result.success) {
                return result
            }
            parsed.push(result.data)
        }
        return {success: true, data: parsed}
    })
}

export interface ObjectSchema<S extends Shape> extends Schema<ShapeOutput<S>> {
    readonly shape: S
    keyof(): { readonly options: ReadonlyArray<keyof S> }
}

export function object<S extends Shape>(shape: S): ObjectSchema<S> {
    const keys = Object.keys(shape) as Array<keyof S>
    const base = makeSchema<ShapeOutput<S>>(input => {
        if (!isPlainRecord(input)) {
            return fail("Expected object")
        }
        const result = {} as ShapeOutput<S>
        for (const key of keys) {
            const parsed = shape[key].safeParse(input[key as string])
            if (!parsed.success) {
                return parsed
            }
            result[key] = parsed.data as ShapeOutput<S>[typeof key]
        }
        return {success: true, data: result}
    })
    return {
        ...base,
        shape,
        keyof: () => ({options: [...keys]}),
    }
}

type DiscriminatedOption = Schema<any> & { readonly shape: Record<string, Schema<any>> }

export function discriminatedUnion<
    K extends string,
    Options extends readonly [DiscriminatedOption, ...DiscriminatedOption[]]
>(discriminator: K, options: Options): Schema<Infer<Options[number]>> {
    return makeSchema<Infer<Options[number]>>(input => {
        if (!isPlainRecord(input)) {
            return fail("Expected object")
        }
        const tag = input[discriminator]
        for (const option of options) {
            const tagSchema = option.shape[discriminator]
            if (tagSchema && tagSchema.safeParse(tag).success) {
                return option.safeParse(input) as SafeParseResult<Infer<Options[number]>>
            }
        }
        return fail(`Invalid discriminator "${discriminator}"`)
    })
}
