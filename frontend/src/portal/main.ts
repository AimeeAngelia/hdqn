import './portal.css'

const $ = <T extends Element = HTMLElement>(selector: string, root: ParentNode = document): T | null =>
  root.querySelector<T>(selector)

const $$ = <T extends Element = HTMLElement>(selector: string, root: ParentNode = document): T[] =>
  Array.from(root.querySelectorAll<T>(selector))

const clamp = (value: number, min: number, max: number): number => Math.min(max, Math.max(min, value))

const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches

/* 标题逐字上浮 */
$$('.split').forEach((el) => {
  const txt = (el.textContent ?? '').trim()
  let html = ''
  for (let i = 0; i < txt.length; i += 1) {
    html += `<span class="ch" style="--i:${i}"><i>${txt[i]}</i></span>`
  }
  el.innerHTML = html
})

/* 跑马灯复制 */
$$('[data-mq]').forEach((track) => {
  track.innerHTML = track.innerHTML + track.innerHTML
})

/* 光标跟随（按需启动 rAF，鼠标静止后自动休眠，避免空转） */
const cur = $('#cur')
const ring = $('#curRing')
if (cur && ring && !reduce && window.matchMedia('(hover:hover)').matches) {
  let mx = 0
  let my = 0
  let rx = 0
  let ry = 0
  let rafId: number | null = null

  const stepRing = () => {
    const dx = mx - rx
    const dy = my - ry
    if (Math.hypot(dx, dy) < 0.25) {
      rx = mx
      ry = my
      ring.style.transform = `translate(${rx}px,${ry}px) translate(-50%,-50%)`
      rafId = null
      return
    }
    rx += dx * 0.16
    ry += dy * 0.16
    ring.style.transform = `translate(${rx}px,${ry}px) translate(-50%,-50%)`
    rafId = requestAnimationFrame(stepRing)
  }

  window.addEventListener(
    'mousemove',
    (e: MouseEvent) => {
      mx = e.clientX
      my = e.clientY
      cur.style.transform = `translate(${mx}px,${my}px) translate(-50%,-50%)`
      if (rafId === null) {
        rafId = requestAnimationFrame(stepRing)
      }
    },
    { passive: true },
  )

  $$('a, button, .dept, .mini, .band-item').forEach((el) => {
    el.addEventListener('mouseenter', () => ring.classList.add('hot'))
    el.addEventListener('mouseleave', () => ring.classList.remove('hot'))
  })
}

/* 进度 / 视差 / 横向滚动 / 时间轴 */
const nav = $('#nav')
const bar = $('#bar')
const gallery = $('#depts')
const track = $('#track')
const steps = $('#steps')
const fill = $('#flowFill')
const blobs = $$('.blob')
const art = $('.hero-art')
const revealEls = $$('.reveal, .step')
let dist = 0

function layout(): void {
  if (!gallery || !track) return
  if (reduce || window.innerWidth <= 900) {
    gallery.style.height = 'auto'
    track.style.transform = ''
    dist = 0
    return
  }
  dist = Math.max(0, track.scrollWidth - window.innerWidth)
  gallery.style.height = `${window.innerHeight + dist}px`
}

function frame(): void {
  const y = window.pageYOffset || document.documentElement.scrollTop
  const vh = window.innerHeight

  if (bar) {
    const max = document.documentElement.scrollHeight - vh
    bar.style.width = `${max > 0 ? (y / max) * 100 : 0}%`
  }
  if (nav) nav.classList.toggle('scrolled', y > 30)

  if (!reduce) {
    blobs.forEach((blob, i) => {
      blob.style.marginTop = `${y * (0.04 + i * 0.03)}px`
    })
    if (art && y < vh) art.style.transform = `translateY(${y * 0.08}px)`
  }

  if (dist > 0 && gallery && track) {
    const gr = gallery.getBoundingClientRect()
    const p = clamp(-gr.top / dist, 0, 1)
    track.style.transform = `translate3d(${-p * dist}px,0,0)`
  }

  if (steps && fill) {
    const sr = steps.getBoundingClientRect()
    const fp = clamp((vh * 0.7 - sr.top) / (sr.height * 0.92), 0, 1)
    fill.style.height = `${fp * 100}%`
  }

  /* 跳转/锚点滚动时，已越过视口顶部的内容直接显示，避免留下空白 */
  for (let i = 0; i < revealEls.length; i += 1) {
    const el = revealEls[i]
    if (el.classList.contains('in')) continue
    const er = el.getBoundingClientRect()
    if (er.bottom < -20) el.classList.add('in')
  }
}

let ticking = false
function onScroll(): void {
  if (ticking) return
  ticking = true
  requestAnimationFrame(() => {
    ticking = false
    frame()
  })
}
window.addEventListener('scroll', onScroll, { passive: true })
window.addEventListener('resize', () => {
  layout()
  onScroll()
})

/* 揭示 */
if ('IntersectionObserver' in window && !reduce) {
  const io = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add('in')
          io.unobserve(entry.target)
        }
      })
    },
    { threshold: 0.14, rootMargin: '0px 0px -6% 0px' },
  )
  $$('.reveal').forEach((el) => io.observe(el))

  const io2 = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add('in')
          io2.unobserve(entry.target)
        }
      })
    },
    { threshold: 0, rootMargin: '0px 0px -10% 0px' },
  )
  $$('.step').forEach((el) => io2.observe(el))
} else {
  $$('.reveal,.step').forEach((el) => el.classList.add('in'))
}

/* 卡片倾斜 */
if (!reduce && window.matchMedia('(hover:hover)').matches) {
  $$('.dept').forEach((card) => {
    card.addEventListener('mousemove', (e: MouseEvent) => {
      const r = card.getBoundingClientRect()
      const dx = (e.clientX - r.left) / r.width - 0.5
      const dy = (e.clientY - r.top) / r.height - 0.5
      card.style.transform = `rotate(0deg) translateY(-8px) perspective(900px) rotateY(${(dx * 5).toFixed(2)}deg) rotateX(${(-dy * 5).toFixed(2)}deg)`
    })
    card.addEventListener('mouseleave', () => {
      card.style.transform = ''
    })
  })
}

/* 数字滚动（开屏结束后启动） */
const counters = $$('[data-count]')
function startCounters(): void {
  if (!counters.length || reduce || !('IntersectionObserver' in window)) return
  const cio = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (!entry.isIntersecting) return
        const el = entry.target as HTMLElement
        const target = parseInt(el.getAttribute('data-count') ?? '0', 10) || 0
        const pad = el.getAttribute('data-pad')
        const suffix = el.getAttribute('data-suffix') ?? ''
        let t0 = 0
        const run = (ts: number) => {
          if (!t0) t0 = ts
          const k = clamp((ts - t0) / 1300, 0, 1)
          const v = Math.round(target * (1 - Math.pow(1 - k, 3)))
          let str = String(v)
          if (pad) {
            const width = parseInt(pad, 10)
            while (str.length < width) str = `0${str}`
          }
          el.textContent = str + suffix
          if (k < 1) requestAnimationFrame(run)
        }
        requestAnimationFrame(run)
        cio.unobserve(el)
      })
    },
    { threshold: 0.6 },
  )
  counters.forEach((counter) => cio.observe(counter))
}

/* 开屏控制（严格保持 3.9s 完整动效与跳过/兜底时序） */
let intro = $('#intro')
const introCount = $('#introCount')
let booted = false

function boot(): void {
  if (booted) return
  booted = true
  document.body.classList.add('booted')
  startCounters()
  /* 动画兜底：无论过渡/动画是否正常，1.9s 后标题强制可见 */
  setTimeout(() => {
    document.body.classList.add('settled')
  }, 1900)
}

function dismissIntro(): void {
  const el = $('#intro')
  if (el) {
    el.style.transition = 'opacity .45s var(--ease)'
    el.style.opacity = '0'
    setTimeout(() => {
      if (el.parentNode) el.parentNode.removeChild(el)
    }, 480)
  }
  document.body.classList.remove('intro-lock')
  boot()
}

if (!intro || reduce) {
  if (intro && intro.parentNode) intro.parentNode.removeChild(intro)
  document.body.classList.remove('intro-lock')
  boot()
} else {
  document.body.classList.add('intro-lock')
  const t0 = performance.now()
  const tickCount = (ts: number) => {
    if (!introCount) return
    const k = Math.min(1, Math.max(0, ((ts || t0) - t0 - 160) / 1500))
    introCount.textContent = `00${Math.round(k * 100)}`.slice(-3)
    if (k < 1) requestAnimationFrame(tickCount)
  }
  tickCount(t0)

  setTimeout(() => {
    if (intro) intro.classList.add('intro-leave')
  }, 1750)
  setTimeout(() => {
    if (intro) intro.classList.add('intro-color')
  }, 2150)
  setTimeout(() => {
    if (intro) intro.classList.add('intro-lift')
    boot()
  }, 2650)
  setTimeout(() => {
    if (intro && intro.parentNode) {
      intro.parentNode.removeChild(intro)
      intro = null
    }
    document.body.classList.remove('intro-lock')
  }, 3900)
  /* 兜底：任何一步卡住也不留白屏，标题 3s 内必须可见 */
  setTimeout(() => {
    if (!booted) boot()
  }, 3000)
  setTimeout(() => {
    if (!booted) dismissIntro()
  }, 6200)

  const skip = () => {
    dismissIntro()
  }
  window.addEventListener('wheel', skip, { passive: true, once: true })
  window.addEventListener('touchstart', skip, { passive: true, once: true })
  window.addEventListener('keydown', skip, { once: true })
  intro.addEventListener('click', skip)
}

const yr = $('#year')
if (yr) yr.textContent = String(new Date().getFullYear())

/* 移动端导航抽屉 */
const menuToggle = $<HTMLButtonElement>('#menuToggle')
const mobileDrawer = $('#mobileDrawer')
if (menuToggle && mobileDrawer) {
  const closeDrawer = () => {
    mobileDrawer.hidden = true
    menuToggle.setAttribute('aria-expanded', 'false')
  }
  menuToggle.addEventListener('click', () => {
    const nextOpen = mobileDrawer.hidden
    mobileDrawer.hidden = !nextOpen
    menuToggle.setAttribute('aria-expanded', String(nextOpen))
  })
  $$('a', mobileDrawer).forEach((link) => {
    link.addEventListener('click', closeDrawer)
  })
  window.addEventListener('resize', () => {
    if (window.innerWidth > 900) closeDrawer()
  })
}

/* 主题切换（与 /app/ 共享 localStorage hdqn_theme） */
const themeToggle = $<HTMLButtonElement>('#themeToggle')
if (themeToggle) {
  const apply = (mode: 'light' | 'dark' | 'system') => {
    const isDark =
      mode === 'dark' ||
      (mode === 'system' && window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches)
    const resolved = isDark ? 'dark' : 'light'
    document.documentElement.setAttribute('data-theme', resolved)
    document.documentElement.style.colorScheme = resolved
    const label = mode === 'system' ? '跟随系统' : mode === 'dark' ? '深色模式' : '浅色模式'
    themeToggle.title = `当前：${label}（点击切换）`
  }
  const getMode = (): 'light' | 'dark' | 'system' => {
    const raw = localStorage.getItem('hdqn_theme')
    return raw === 'light' || raw === 'dark' || raw === 'system' ? raw : 'system'
  }
  apply(getMode())
  themeToggle.addEventListener('click', () => {
    const cur = getMode()
    const next = cur === 'light' ? 'dark' : cur === 'dark' ? 'system' : 'light'
    localStorage.setItem('hdqn_theme', next)
    apply(next)
  })
  if (window.matchMedia) {
    window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
      if (getMode() === 'system') apply('system')
    })
  }
}

layout()
frame()
window.addEventListener('load', () => {
  layout()
  onScroll()
})
