import { Select } from 'antd'

interface Props {
  value?: string[]
  onChange?: (value: string[]) => void
  people: string[]
  placeholder?: string
}

/** 后端多人署名统一用英文逗号分隔，这里负责与数组互转 */
export function toPeopleList(value: string | null | undefined): string[] {
  if (!value) return []
  return value
    .split(/[,，、;；/|]/)
    .map((name) => name.trim())
    .filter((name, index, list) => name.length > 0 && list.indexOf(name) === index)
}

export function toPeopleText(list: string[] | null | undefined): string | null {
  if (!list || list.length === 0) return null
  const names = list.map((name) => name.trim()).filter((name) => name.length > 0)
  if (names.length === 0) return null
  return Array.from(new Set(names)).join(',')
}

/** 展示用：多人之间用顿号 */
export function displayPeople(value: string | null | undefined): string {
  return toPeopleList(value).join('、')
}

/** 多人署名输入：可从历史人员里选，也可直接输入新名字 */
export default function PeopleInput({ value, onChange, people, placeholder }: Props) {
  return (
    <Select
      mode="tags"
      allowClear
      showSearch
      value={value ?? []}
      onChange={(next: string[]) => onChange?.(next)}
      options={people.map((name) => ({ value: name, label: name }))}
      tokenSeparators={[',', '，', '、', '/', '；', ';']}
      placeholder={placeholder ?? '可填多人，逗号或回车分隔'}
      filterOption={(input, option) => String(option?.value ?? '').includes(input)}
      notFoundContent={null}
      maxTagCount="responsive"
    />
  )
}
