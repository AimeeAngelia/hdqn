import type { WeeklyActivity, WeeklyIssue } from '../types/weekly'

/** 秀米原图 mmbiz CDN（贴进公众号后与已发布推文完全一致） */
const DECO_URL = {
  rib: 'https://mmbiz.qpic.cn/mmbiz_png/6Sjcpxeyq7Bag5RKHRQ20vczeHGenjDShHpWJzGm7CckfH8qotNhAZiaSe2TNkSqPooRPdicC83Jz1zicCbqNyNUoj4s374L0PUcKNRU46cqt4/640?wx_fmt=png&amp;from=appmsg',
  a3: 'https://mmbiz.qpic.cn/sz_mmbiz_png/6Sjcpxeyq7B581bLjonbwqGmF4aeqSEDIc5icPTaibtqHIZxtxfN9PGgibEpkABxEUH9ljQ8Y2AibKicnjNXiamGMQ9emRtick0JnmibY8siatPh0hWU/640?wx_fmt=png&amp;from=appmsg',
  chev: 'https://mmbiz.qpic.cn/mmbiz_png/6Sjcpxeyq7BwYs6TNcaOMjibuM6IVWqibc4bdhpl1UYgBoupLYxAXxHB45ngBbjACjwugBNz5N5vx2aGd6Cj0dKNvaZ1d7AHHBVVClkRJqrGQ/640?wx_fmt=png&amp;from=appmsg',
}

/** 预览用轻量 SVG Data URI（离线稳定、体积小，复制时切换回 mmbiz CDN） */
const DECO_PREVIEW = {
  rib: `data:image/svg+xml;charset=utf-8,${encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 12"><path d="M0 6 L120 6" stroke="#F84531" stroke-width="5" stroke-linecap="round"/><circle cx="14" cy="6" r="4" fill="#FFD166"/><circle cx="106" cy="6" r="4" fill="#FFD166"/></svg>',
  )}`,
  a3: `data:image/svg+xml;charset=utf-8,${encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 12 24"><path d="M2 2 L10 12 L2 22" fill="none" stroke="#FFFFFF" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  )}`,
  chev: `data:image/svg+xml;charset=utf-8,${encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 20 20"><path d="M4 3 L11 10 L4 17 M10 3 L17 10 L10 17" fill="none" stroke="#F84531" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  )}`,
}

const PAPER = 'rgb(249, 237, 223)'
const PULL = 26

const esc = (s: unknown) =>
  String(s ?? '').replace(/[&<>"']/g, (c) =>
    ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c] ?? c),
  )

const plainLines = (s: string | null | undefined) =>
  String(s ?? '')
    .split('\n')
    .map((x) => x.trim())
    .filter(Boolean)

function deco(role: keyof typeof DECO_URL, forCopy: boolean): string {
  return forCopy ? DECO_URL[role] : DECO_PREVIEW[role]
}

const TPL = {
  ribTop: `<section style="display: flex;flex-flow: column;box-sizing: border-box;"><section style="z-index: 1;box-sizing: border-box;"><section style="text-align: right;line-height: 0;margin: 0px 0px -3px;box-sizing: border-box;"><section style="max-width: 100%;vertical-align: middle;display: inline-block;line-height: 0;width: 117px;height: auto;box-sizing: border-box;"><img src="%%D_RIB%%" style="vertical-align: middle;max-width: 100%;width: 100%;box-sizing: border-box;"></section></section></section></section>`,
  ribBottom: `<section style="display: flex;flex-flow: column;box-sizing: border-box;"><section style="z-index: 1;box-sizing: border-box;"><section style="text-align: left;line-height: 0;margin: -4px 0px 10px;box-sizing: border-box;"><section style="max-width: 100%;vertical-align: middle;display: inline-block;line-height: 0;width: 117px;height: auto;box-sizing: border-box;"><img src="%%D_RIB%%" style="vertical-align: middle;max-width: 100%;width: 100%;box-sizing: border-box;"></section></section></section></section>`,
  introPre: `<section style="margin: 0px;box-sizing: border-box;"><section style="display: block;vertical-align: top;padding: 19px 20px;margin: 0px;background-color: rgb(248, 237, 223);box-sizing: border-box;"><section style="text-align: justify;color: rgb(0, 0, 0);padding: 0px 8px;font-size: 15px;letter-spacing: 2px;line-height: 2;box-sizing: border-box;">`,
  pPlain: `<p style="white-space: normal;margin: 0px;padding: 0px;box-sizing: border-box;"><span>%%T%%</span></p>`,
  introSuf: `</section></section></section>`,
  arrows: `<section style="text-align: center;justify-content: center;display: flex;flex-flow: row;margin: 10px 0px 0px;box-sizing: border-box;">%%ARROWS%%</section>`,
  arrowCell: `<section style="display: inline-block;vertical-align: top;width: 15px;align-self: flex-start;flex: 0 0 auto;height: auto;box-sizing: border-box;"><section style="justify-content: center;display: flex;flex-flow: row;margin: 0px;box-sizing: border-box;"><section style="display: inline-block;width: 8px;vertical-align: top;align-self: flex-start;flex: 0 0 auto;height: auto;background-color: rgb(234, 71, 61);box-sizing: border-box;"><section style="margin: 0px;line-height: 0;box-sizing: border-box;"><section style="max-width: 100%;vertical-align: middle;display: inline-block;line-height: 0;width: 8px;height: auto;box-sizing: border-box;"><img src="%%D_A3%%" style="vertical-align: middle;max-width: 100%;width: 8px;box-sizing: border-box;"></section></section></section></section></section>`,
  section: `<section style="text-align: center;justify-content: center;display: flex;flex-flow: row;margin: 0px;box-sizing: border-box;"><section style="display: inline-block;vertical-align: middle;width: 20px;flex: 0 0 auto;height: auto;align-self: center;padding: 0px;box-sizing: border-box;"><section style="text-align: left;line-height: 0;box-sizing: border-box;"><section style="max-width: 100%;vertical-align: middle;display: inline-block;line-height: 0;width: 15px;height: auto;box-sizing: border-box;"><img src="%%D_CHEV%%" style="vertical-align: middle;max-width: 100%;width: 100%;box-sizing: border-box;"></section></section></section><section style="display: inline-block;vertical-align: middle;width: auto;align-self: center;flex: 0 0 auto;min-width: 5%;max-width: 100%;height: auto;padding: 0px 3px;box-sizing: border-box;"><section style="color: rgb(30, 30, 30);font-size: 19px;box-sizing: border-box;"><p style="margin: 0px;padding: 0px;box-sizing: border-box;"><strong style="box-sizing: border-box;"><span>%%TXT%%</span></strong></p></section></section><section style="display: inline-block;vertical-align: middle;width: 20px;flex: 0 0 auto;height: auto;align-self: center;box-sizing: border-box;"><section style="text-align: left;line-height: 0;transform: rotateY(180deg);-webkit-transform: rotateY(180deg);box-sizing: border-box;"><section style="max-width: 100%;vertical-align: middle;display: inline-block;line-height: 0;width: 15px;height: auto;box-sizing: border-box;"><img src="%%D_CHEV%%" style="vertical-align: middle;max-width: 100%;width: 100%;box-sizing: border-box;"></section></section></section></section>`,
  num: `<section style="background-color: rgb(249, 237, 223);text-align: center;line-height: 0;font-size: 0;padding: 0px 0px 4px;box-sizing: border-box;"><section style="display: inline-block;width: 74px;height: 22px;overflow: hidden;border-bottom: 1px solid rgb(233, 52, 32);box-sizing: border-box;font-size: 26px;line-height: 1;color: rgb(255, 255, 255);text-shadow: rgb(248, 69, 49) 1px 1px 0px, rgb(248, 69, 49) 1px -1px 0px, rgb(248, 69, 49) -1px 1px 0px, rgb(248, 69, 49) -1px -1px 0px, rgb(248, 69, 49) 0px 1.4px 0px, rgb(248, 69, 49) 0px -1.4px 0px, rgb(248, 69, 49) -1.4px 0px 0px, rgb(248, 69, 49) 1.4px 0px 0px;vertical-align: top;text-align: center;"><p style="margin: 0px;padding: 0px;box-sizing: border-box;"><strong style="box-sizing: border-box;"><span>%%NUM%%</span></strong></p></section></section>`,
  titlePre: `<section style="text-align: center;justify-content: center;display: flex;flex-flow: row;margin: 0px 0px 10px;box-sizing: border-box;"><section style="display: inline-block;vertical-align: middle;width: 20px;flex: 0 0 auto;height: auto;align-self: center;padding: 0px;box-sizing: border-box;"><section style="text-align: left;line-height: 0;box-sizing: border-box;"><section style="max-width: 100%;vertical-align: middle;display: inline-block;line-height: 0;width: 15px;height: auto;box-sizing: border-box;"><img src="%%D_CHEV%%" style="vertical-align: middle;max-width: 100%;width: 100%;box-sizing: border-box;"></section></section></section><section style="display: inline-block;vertical-align: middle;width: auto;align-self: center;flex: 0 0 auto;min-width: 5%;max-width: 82%;height: auto;padding: 0px 3px;box-sizing: border-box;"><section style="color: rgb(30, 30, 30);box-sizing: border-box;">`,
  pTitle: `<p style="margin: 0px;padding: 0px;box-sizing: border-box;"><strong style="box-sizing: border-box;"><span>%%T%%</span></strong></p>`,
  titleSuf: `</section></section><section style="display: inline-block;vertical-align: middle;width: 20px;flex: 0 0 auto;height: auto;align-self: center;box-sizing: border-box;"><section style="text-align: left;line-height: 0;transform: rotateY(180deg);-webkit-transform: rotateY(180deg);box-sizing: border-box;"><section style="max-width: 100%;vertical-align: middle;display: inline-block;line-height: 0;width: 15px;height: auto;box-sizing: border-box;"><img src="%%D_CHEV%%" style="vertical-align: middle;max-width: 100%;width: 100%;box-sizing: border-box;"></section></section></section></section>`,
  pill: `<section style="text-align: left;justify-content: flex-start;display: flex;flex-flow: row;margin: 10px 0px 0px;box-sizing: border-box;"><section style="display: inline-block;vertical-align: middle;width: 20px;flex: 0 0 auto;height: auto;align-self: center;padding: 0px;box-sizing: border-box;"><section style="line-height: 0;box-sizing: border-box;"><section style="max-width: 100%;vertical-align: middle;display: inline-block;line-height: 0;width: 15px;height: auto;box-sizing: border-box;"><img src="%%D_CHEV%%" style="vertical-align: middle;max-width: 100%;width: 100%;box-sizing: border-box;"></section></section></section><section style="display: inline-block;vertical-align: middle;width: auto;align-self: center;flex: 0 0 auto;background-color: rgb(248, 69, 49);min-width: 5%;max-width: 100%;height: auto;padding: 2px 12px;border-radius: 15px;overflow: hidden;box-sizing: border-box;"><section style="text-align: justify;color: rgb(249, 237, 223);font-size: 13.5px;box-sizing: border-box;"><p style="white-space: normal;margin: 0px;padding: 0px;box-sizing: border-box;"><strong style="box-sizing: border-box;"><span>%%LBL%%</span></strong></p></section></section></section>`,
  bodyPre: `<section style="text-align: left;justify-content: flex-start;display: flex;flex-flow: row;margin: 0px 0px 10px;box-sizing: border-box;"><section style="display: inline-block;width: auto;vertical-align: top;align-self: flex-start;flex: 100 100 0%;border-style: solid;border-width: 0px 0px 0px 1px;border-color: rgba(248, 69, 49, 0.49);height: auto;margin: 0px 0px 0px 8px;padding: 12px 14px;box-sizing: border-box;"><section style="text-align: justify;font-size: 14.5px;line-height: 1.9;letter-spacing: 1.5px;padding: 0px 4px;box-sizing: border-box;">`,
  pBody: `<p style="white-space: normal;margin: 0px;padding: 0px;box-sizing: border-box;"><span>%%T%%</span></p>`,
  bodySuf: `</section></section></section>`,
  poster: `<section style="text-align: center;padding: 10px 20px;line-height: 0;box-sizing: border-box;"><img src="%%POSTER%%" style="max-width: 100%;height: auto;border-radius: 6px;vertical-align: middle;box-sizing: border-box;"></section>`,
  outroPre: `<section style="text-align: center;color: rgb(0, 0, 0);letter-spacing: 2px;line-height: 2;padding: 8px 12px;box-sizing: border-box;">`,
  pRed: `<p style="margin: 0px;padding: 0px;box-sizing: border-box;"><strong style="box-sizing: border-box;"><span style="color: rgb(239, 54, 46);box-sizing: border-box;"><span>%%T%%</span></span></strong></p>`,
  pDark: `<p style="margin: 0px;padding: 0px;box-sizing: border-box;"><span>%%T%%</span></p>`,
  outroSuf: `</section>`,
  end: `<section style="text-align: center;justify-content: center;display: flex;flex-flow: row;margin: 12px 0px;box-sizing: border-box;"><span style="display:inline-block;width:10px;height:10px;border-radius:50%;background:rgb(239,54,46);align-self:center;"></span><span style="padding:0 14px;font-size:13px;letter-spacing:3px;color:rgb(239,54,46);font-weight:700;">%%ENDTXT%%</span><span style="display:inline-block;width:10px;height:10px;border-radius:50%;background:rgb(239,54,46);align-self:center;"></span></section>`,
}

function paragraphs(pre: string, sample: string, suf: string, lines: string[]): string {
  const arr = lines.length ? lines : ['']
  return pre + arr.map((l) => sample.replace('%%T%%', esc(l))).join('') + suf
}

function formatOrgLines(a: WeeklyActivity): string[] {
  const lines: string[] = []
  if (a.hostUnit) lines.push(`主办：${a.hostUnit}`)
  if (a.organizerUnit) lines.push(`承办：${a.organizerUnit}`)
  if (a.coOrganizerUnit) lines.push(`协办：${a.coOrganizerUnit}`)
  return lines
}

function formatSpeakerLines(a: WeeklyActivity): string[] {
  if (!a.hasSpeaker || !a.speakers || a.speakers.length === 0) return []
  return a.speakers.map((s) => {
    const head = [s.name, s.title].filter(Boolean).join('，')
    return s.bio ? `${head}（${s.bio}）` : head
  })
}

function formatAudienceLine(a: WeeklyActivity): string[] {
  const tags = (a.audienceTags || []).join('、')
  const parts = [tags, a.audienceDetail].filter(Boolean)
  return parts.length ? [parts.join('；')] : []
}

function formatPlaceLines(a: WeeklyActivity): string[] {
  const campusStr = (a.campuses || []).join(' / ')
  const lines: string[] = []
  if (campusStr && a.locationDetail) {
    lines.push(`${campusStr} · ${a.locationDetail}`)
  } else if (a.locationDetail) {
    lines.push(a.locationDetail)
  } else if (campusStr) {
    lines.push(campusStr)
  }
  return lines
}

function formatSignupLines(a: WeeklyActivity): string[] {
  const lines: string[] = []
  if (a.signupMode === 'none') {
    lines.push('无需报名，到场即可参与')
  } else if (a.signupMode === 'ticket') {
    lines.push('凭门票参与')
  } else {
    lines.push('需要提前报名')
  }
  if (a.signupChannel) lines.push(`渠道：${a.signupChannel}`)
  if (a.signupDeadline) lines.push(`截止：${a.signupDeadline}`)
  return lines
}

function renderField(label: string, lines: string[], forCopy: boolean): string {
  if (!lines.length) return ''
  return (
    TPL.pill.replace('%%LBL%%', esc(label)).replace(/%%D_CHEV%%/g, deco('chev', forCopy)) +
    paragraphs(TPL.bodyPre, TPL.pBody, TPL.bodySuf, lines)
  )
}

function renderPosters(act: WeeklyActivity, forCopy: boolean): string {
  const usable = (act.posters || []).filter((p) => p.allowArticleUse !== false)
  if (!usable.length && !act.signupQrUrl) return ''
  const chunks: string[] = []
  usable.forEach((p, idx) => {
    const src = p.url || `/api/v1/weekly/files/${p.fileId}`
    if (forCopy) {
      chunks.push(
        `<section style="background-color: ${PAPER};text-align: center;line-height: 0;padding: 10px 14px;box-sizing: border-box;">` +
          `<section style="border: 1px dashed #DFBFA6;border-radius: 6px;padding: 26px 12px;text-align: center;color: #B98A6E;font-size: 13px;letter-spacing: 1px;line-height: 1.8;box-sizing: border-box;">` +
          `<p style="margin: 0px;padding: 0px;"><span>此处插入海报 ${idx + 1}（${esc(act.unitName)} · ${esc(act.title)}）</span></p>` +
          `<p style="margin: 0px;padding: 0px;"><span>请在公众号后台点击「图片」上传下载的 ZIP 素材</span></p>` +
          `</section></section>`,
      )
    } else {
      chunks.push(TPL.poster.replace('%%POSTER%%', esc(src)))
    }
  })
  if (act.signupQrUrl) {
    if (forCopy) {
      chunks.push(
        `<section style="background-color: ${PAPER};text-align: center;line-height: 0;padding: 8px 14px;box-sizing: border-box;">` +
          `<section style="border: 1px dashed #DFBFA6;border-radius: 6px;padding: 18px 12px;text-align: center;color: #B98A6E;font-size: 12.5px;line-height: 1.7;box-sizing: border-box;">` +
          `<p style="margin: 0px;"><span>此处插入报名二维码（${esc(act.title)}）</span></p>` +
          `</section></section>`,
      )
    } else {
      chunks.push(
        `<section style="text-align: center;padding: 8px 20px;box-sizing: border-box;">` +
          `<img src="${esc(act.signupQrUrl)}" style="max-width: 150px;height: auto;border-radius: 8px;border: 1px solid #eadcc9;">` +
          `<p style="margin: 4px 0 0;font-size: 11.5px;color: #9c7b63;">扫码报名</p></section>`,
      )
    }
  }
  return chunks.join('')
}

export function wechatTitleOf(issue: Pick<WeeklyIssue, 'weekLabel' | 'dateRange' | 'titlePreview'> | null): string {
  if (!issue) return '团团周历'
  if (issue.titlePreview) return issue.titlePreview
  return `团团周历丨${issue.weekLabel}活动预告（${issue.dateRange}）`
}

export function buildWeeklyArticleHtml(
  issue: Pick<WeeklyIssue, 'introText' | 'outroRed' | 'outroDark' | 'endWord'>,
  schoolList: WeeklyActivity[],
  collegeList: WeeklyActivity[],
  forCopy: boolean,
): string {
  let unitSeq = 0
  const unit = (inner: string, padTop: number, padBottom: number) => {
    const pad =
      (padTop ? `padding-top:${padTop}px;` : '') + (padBottom ? `padding-bottom:${padBottom}px;` : '')
    const pull = forCopy && unitSeq++ > 0 ? `margin-top: -${PULL}px;` : ''
    return (
      `<section style="background-color: ${PAPER};box-sizing: border-box;">` +
      `<section style="background-color: ${PAPER};box-sizing: border-box;${pad}${pull}">${inner}</section>` +
      `</section>`
    )
  }

  const SKIN = `background-color: ${PAPER};box-sizing: border-box;font-style: normal;font-weight: 400;text-align: justify;font-size: 16px;color: rgb(62, 62, 62);`
  let html =
    `<section data-pm-slice="0 0 []" style="background-color: ${PAPER};box-sizing: border-box;">` +
    `<section style="${SKIN}">`

  const arrowsInner = TPL.arrowCell.repeat(3).replace(/%%D_A3%%/g, deco('a3', forCopy))
  html += unit(
    TPL.ribTop.replace(/%%D_RIB%%/g, deco('rib', forCopy)) +
      paragraphs(TPL.introPre, TPL.pPlain, TPL.introSuf, plainLines(issue.introText)) +
      TPL.ribBottom.replace(/%%D_RIB%%/g, deco('rib', forCopy)) +
      TPL.arrows.replace('%%ARROWS%%', arrowsInner),
    10,
    10,
  )

  const LINE = 24
  const renderBlock = (list: WeeklyActivity[], headerTitle: string) => {
    if (!list.length) return ''
    let s = unit(
      TPL.section.replace('%%TXT%%', esc(headerTitle)).replace(/%%D_CHEV%%/g, deco('chev', forCopy)),
      LINE,
      10 + LINE,
    )
    list.forEach((act, idx) => {
      const num = String(idx + 1).padStart(2, '0')
      const titleLines: string[] = []
      if (act.level === 'college' && act.unitName) titleLines.push(act.unitName)
      titleLines.push(act.title)

      let a = TPL.num.replace('%%NUM%%', num)
      a += paragraphs(TPL.titlePre, TPL.pTitle, TPL.titleSuf, titleLines).replace(
        /%%D_CHEV%%/g,
        deco('chev', forCopy),
      )
      a += renderField('活动主题', plainLines(act.theme), forCopy)
      a += renderField('活动时间', act.formattedTime ? [act.formattedTime] : [], forCopy)
      a += renderField('活动地点', formatPlaceLines(act), forCopy)
      a += renderField('组织单位', formatOrgLines(act), forCopy)
      a += renderField('参与对象', formatAudienceLine(act), forCopy)
      a += renderField('活动看点', plainLines(act.highlights), forCopy)
      a += renderField('主讲人/嘉宾', formatSpeakerLines(act), forCopy)
      a += renderField('报名/参与方式', formatSignupLines(act), forCopy)
      a += renderPosters(act, forCopy)
      s += unit(a, 10, LINE)
    })
    return s
  }

  html += renderBlock(schoolList, '校级活动')
  html += renderBlock(collegeList, '院级活动')

  const reds = plainLines(issue.outroRed)
  const darks = plainLines(issue.outroDark)
  if (reds.length || darks.length) {
    html += unit(
      TPL.outroPre +
        reds.map((l) => TPL.pRed.replace('%%T%%', esc(l))).join('') +
        darks.map((l) => TPL.pDark.replace('%%T%%', esc(l))).join('') +
        TPL.outroSuf,
      8,
      4,
    )
  }
  html += unit(TPL.end.replace('%%ENDTXT%%', esc(issue.endWord || 'END')), 4, 14)
  html += '</section></section>'
  return html
}

export async function copyRichHtmlToWechat(html: string): Promise<boolean> {
  const holder = document.createElement('div')
  holder.setAttribute('contenteditable', 'true')
  holder.style.cssText = 'position:fixed;left:-99999px;top:0;width:677px;background-color:#F9EDDF;'
  holder.innerHTML = html
  document.body.appendChild(holder)

  let ok = false
  try {
    const sel = window.getSelection()
    const range = document.createRange()
    range.selectNodeContents(holder)
    sel?.removeAllRanges()
    sel?.addRange(range)
    ok = document.execCommand('copy')
    sel?.removeAllRanges()
  } catch {
    ok = false
  } finally {
    holder.remove()
  }

  if (!ok && navigator.clipboard && typeof ClipboardItem !== 'undefined') {
    try {
      const plain = html.replace(/<[^>]+>/g, '')
      await navigator.clipboard.write([
        new ClipboardItem({
          'text/html': new Blob([html], { type: 'text/html;charset=utf-8' }),
          'text/plain': new Blob([plain], { type: 'text/plain;charset=utf-8' }),
        }),
      ])
      ok = true
    } catch {
      ok = false
    }
  }
  return ok
}

export function downloadBlob(filename: string, blob: Blob): void {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 4000)
}

export function exportWeeklyStandaloneHtml(title: string, html: string): void {
  const doc = `<!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${esc(title)}</title><style>body{margin:0;background:#F9EDDF;}</style></head><body><div style="max-width:414px;margin:0 auto;background:#F9EDDF;">${html}</div></body></html>`
  downloadBlob(`${title.replace(/[｜|丨/\\:*?"<>]/g, '-')}.html`, new Blob([doc], { type: 'text/html;charset=utf-8' }))
}

const CRC_TABLE = (() => {
  const t = new Uint32Array(256)
  for (let n = 0; n < 256; n++) {
    let c = n
    for (let k = 0; k < 8; k++) c = (c & 1) !== 0 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
    t[n] = c >>> 0
  }
  return t
})()

function crc32(u8: Uint8Array): number {
  let c = 0xffffffff
  for (let i = 0; i < u8.length; i++) c = CRC_TABLE[(c ^ u8[i]) & 0xff] ^ (c >>> 8)
  return (c ^ 0xffffffff) >>> 0
}

export function makeStoreZip(files: Array<{ name: string; data: Uint8Array }>): Blob {
  const enc = new TextEncoder()
  const chunks: Uint8Array[] = []
  const central: Uint8Array[] = []
  let offset = 0
  const dt = new Date()
  const dosTime = ((dt.getHours() << 11) | (dt.getMinutes() << 5) | (dt.getSeconds() >> 1)) & 0xffff
  const dosDate = (((dt.getFullYear() - 1980) << 9) | ((dt.getMonth() + 1) << 5) | dt.getDate()) & 0xffff

  for (const f of files) {
    const name = enc.encode(f.name)
    const crc = crc32(f.data)
    const size = f.data.length

    const lh = new Uint8Array(30 + name.length)
    const dv = new DataView(lh.buffer)
    dv.setUint32(0, 0x04034b50, true)
    dv.setUint16(4, 20, true)
    dv.setUint16(6, 0x0800, true)
    dv.setUint16(8, 0, true)
    dv.setUint16(10, dosTime, true)
    dv.setUint16(12, dosDate, true)
    dv.setUint32(14, crc, true)
    dv.setUint32(18, size, true)
    dv.setUint32(22, size, true)
    dv.setUint16(26, name.length, true)
    lh.set(name, 30)
    chunks.push(lh, f.data)

    const ch = new Uint8Array(46 + name.length)
    const cdv = new DataView(ch.buffer)
    cdv.setUint32(0, 0x02014b50, true)
    cdv.setUint16(4, 20, true)
    cdv.setUint16(6, 20, true)
    cdv.setUint16(8, 0x0800, true)
    cdv.setUint16(10, 0, true)
    cdv.setUint16(12, dosTime, true)
    cdv.setUint16(14, dosDate, true)
    cdv.setUint32(16, crc, true)
    cdv.setUint32(20, size, true)
    cdv.setUint32(24, size, true)
    cdv.setUint16(28, name.length, true)
    cdv.setUint32(42, offset, true)
    ch.set(name, 46)
    central.push(ch)

    offset += lh.length + size
  }

  const cdSize = central.reduce((sum, c) => sum + c.length, 0)
  const eocd = new Uint8Array(22)
  const edv = new DataView(eocd.buffer)
  edv.setUint32(0, 0x06054b50, true)
  edv.setUint16(8, files.length, true)
  edv.setUint16(10, files.length, true)
  edv.setUint32(12, cdSize, true)
  edv.setUint32(16, offset, true)

  const parts: BlobPart[] = [...chunks, ...central, eocd].map(
    (u) => u.buffer.slice(u.byteOffset, u.byteOffset + u.byteLength) as ArrayBuffer,
  )
  return new Blob(parts, { type: 'application/zip' })
}

export async function exportActivityPostersZip(
  title: string,
  activities: WeeklyActivity[],
): Promise<number> {
  const entries: Array<{ name: string; data: Uint8Array }> = []
  let seq = 0
  for (const act of activities) {
    seq += 1
    const prefix = `${act.level === 'school' ? '校级' : '院级'}-${String(seq).padStart(2, '0')}-${act.unitName}-${act.title}`.replace(
      /[\\/:*?"<>|\s]+/g,
      '_',
    )
    const posters = act.posters || []
    for (let i = 0; i < posters.length; i++) {
      const p = posters[i]
      const url = p.url || `/api/v1/weekly/files/${p.fileId}`
      try {
        const res = await fetch(url, { credentials: 'same-origin' })
        if (!res.ok) continue
        const mime = res.headers.get('content-type') || 'image/png'
        const ext = mime.includes('jpeg') ? 'jpg' : mime.includes('webp') ? 'webp' : mime.includes('gif') ? 'gif' : 'png'
        const data = new Uint8Array(await res.arrayBuffer())
        entries.push({ name: `${prefix}-海报${i + 1}.${ext}`, data })
      } catch {
        // 跳过单张失败图片
      }
    }
    if (act.signupQrUrl) {
      try {
        const res = await fetch(act.signupQrUrl, { credentials: 'same-origin' })
        if (res.ok) {
          const mime = res.headers.get('content-type') || 'image/png'
          const ext = mime.includes('jpeg') ? 'jpg' : mime.includes('webp') ? 'webp' : 'png'
          entries.push({ name: `${prefix}-报名二维码.${ext}`, data: new Uint8Array(await res.arrayBuffer()) })
        }
      } catch {
        // 跳过失败二维码
      }
    }
  }
  if (entries.length === 0) return 0
  const blob = makeStoreZip(entries)
  downloadBlob(`${title.replace(/[｜|丨/\\:*?"<>]/g, '-')}-素材包.zip`, blob)
  return entries.length
}
