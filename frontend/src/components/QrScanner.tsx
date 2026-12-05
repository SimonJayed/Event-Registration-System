import { BarcodeFormat, BrowserQRCodeReader, type IScannerControls } from '@zxing/browser'
import { useCallback, useEffect, useRef, useState } from 'react'
import { extractTicketCode, shouldSuppressDuplicateScan } from '../utils/qrScannerHelpers'
import { Icon } from './Icons'
import { Notice } from './States'

const TRANSIENT_DECODE_ERRORS = new Set([
  'NotFoundException',
  'ChecksumException',
  'FormatException',
])

// ZXing DecodeHintType numeric keys: 2 = POSSIBLE_FORMATS, 3 = TRY_HARDER.
const QR_SCANNER_HINTS = new Map<number, unknown>([
  [2, [BarcodeFormat.QR_CODE]],
  [3, true],
])

function describeCameraError(error: unknown): string {
  if (error instanceof DOMException) {
    if (error.name === 'NotAllowedError' || error.name === 'PermissionDeniedError') {
      return 'Camera permission was denied. Allow camera access in your browser settings or use manual entry.'
    }
    if (error.name === 'NotFoundError' || error.name === 'DevicesNotFoundError') {
      return 'No camera was found on this device. Use manual ticket-code entry.'
    }
    if (error.name === 'NotReadableError' || error.name === 'TrackStartError') {
      return 'The camera is already in use by another application.'
    }
  }
  return 'Camera scanning could not be started. Use manual ticket-code entry.'
}

function stopStreamResources(
  controls: IScannerControls | null,
  video: HTMLVideoElement | null,
) {
  controls?.stop()
  if (video && video.srcObject instanceof MediaStream) {
    video.srcObject.getTracks().forEach((track) => track.stop())
    video.srcObject = null
  }
}

function getCameraUnavailableMessage(): string {
  if (typeof window !== 'undefined' && window.isSecureContext === false) {
    return 'Camera access requires a secure (HTTPS) connection or localhost. Use manual ticket-code entry.'
  }
  return 'Camera access is not supported in this browser. Use manual ticket-code entry.'
}

interface QrScannerProps {
  disabled?: boolean
  disabledReason?: string
  submitting?: boolean
  onScan: (ticketCode: string) => Promise<void>
}

export function QrScanner({
  disabled = false,
  disabledReason,
  submitting = false,
  onScan,
}: QrScannerProps) {
  const videoRef = useRef<HTMLVideoElement>(null)
  const controlsRef = useRef<IScannerControls | null>(null)
  const lastScanRef = useRef<{ code: string; at: number } | null>(null)
  const busyRef = useRef(false)
  const startingRef = useRef(false)
  const unmountedRef = useRef(false)
  const disabledRef = useRef(disabled)
  const submittingRef = useRef(submitting)
  const [active, setActive] = useState(false)
  const [starting, setStarting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    submittingRef.current = submitting
  }, [submitting])

  useEffect(() => {
    disabledRef.current = disabled
  }, [disabled])

  const stopTracks = useCallback(() => {
    stopStreamResources(controlsRef.current, videoRef.current)
    controlsRef.current = null
  }, [])

  const stopCamera = useCallback(() => {
    stopTracks()
    startingRef.current = false
    setActive(false)
    setStarting(false)
  }, [stopTracks])

  useEffect(() => {
    unmountedRef.current = false
    return () => {
      unmountedRef.current = true
      stopTracks()
    }
  }, [stopTracks])

  useEffect(() => {
    if (disabled) {
      stopTracks()
      startingRef.current = false
    }
  }, [disabled, stopTracks])

  const isScanning = active && !disabled

  async function startCamera() {
    if (disabled || active || starting || startingRef.current) return
    if (!navigator.mediaDevices?.getUserMedia) {
      setError(getCameraUnavailableMessage())
      return
    }
    if (!videoRef.current) {
      setError('Camera preview is not ready.')
      return
    }

    setError(null)
    startingRef.current = true
    setStarting(true)
    try {
      const reader = new BrowserQRCodeReader(QR_SCANNER_HINTS, {
        delayBetweenScanAttempts: 200,
        delayBetweenScanSuccess: 500,
      })
      const controls = await reader.decodeFromConstraints(
        {
          video: {
            facingMode: { ideal: 'environment' },
            width: { ideal: 1280 },
            height: { ideal: 720 },
          },
        },
        videoRef.current,
        (result, decodeError) => {
          if (result) {
            const code = extractTicketCode(result.getText())
            if (!code) {
              setError('Scanned QR code does not contain a valid ticket code.')
              return
            }
            const now = Date.now()
            if (busyRef.current || submittingRef.current) return
            if (shouldSuppressDuplicateScan(code, lastScanRef.current, now)) return

            lastScanRef.current = { code, at: now }
            busyRef.current = true
            setError(null)
            void onScan(code).finally(() => {
              busyRef.current = false
            })
          } else if (decodeError && !TRANSIENT_DECODE_ERRORS.has(decodeError.name)) {
            setError('Could not read the QR code. Hold it steady or use manual entry.')
          }
        },
      )
      if (unmountedRef.current || disabledRef.current) {
        stopStreamResources(controls, videoRef.current)
        return
      }
      controlsRef.current = controls
      setActive(true)
      void videoRef.current.play().catch(() => undefined)
    } catch (cause) {
      stopCamera()
      setError(describeCameraError(cause))
    } finally {
      startingRef.current = false
      if (!unmountedRef.current) {
        setStarting(false)
      }
    }
  }

  return (
    <div className="mt-7 border-t border-line pt-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-base font-semibold text-ink">Camera QR scanner</h3>
          <p className="mt-1 text-sm text-muted">
            Point the camera at an attendee QR code to check in automatically.
          </p>
        </div>
        {!isScanning ? (
          <button
            aria-describedby={disabled && disabledReason ? 'qr-scanner-disabled-reason' : undefined}
            className="button-secondary button-sm"
            disabled={disabled || starting}
            onClick={() => void startCamera()}
            type="button"
          >
            <Icon name="camera" size={16} />
            {starting ? 'Starting camera' : 'Start camera'}
          </button>
        ) : (
          <button
            className="button-secondary button-sm"
            onClick={stopCamera}
            type="button"
          >
            <Icon name="close" size={16} />
            Stop camera
          </button>
        )}
      </div>

      {disabled && disabledReason && (
        <p className="mt-3 text-sm text-amber" id="qr-scanner-disabled-reason" role="status">
          {disabledReason}
        </p>
      )}

      {error && (
        <div className="mt-4">
          <Notice tone="error">{error}</Notice>
        </div>
      )}

      <div
        className={
          starting || isScanning
            ? 'mt-4 overflow-hidden rounded-lg border border-line bg-ink/5'
            : 'hidden'
        }
      >
        <video
          ref={videoRef}
          autoPlay
          className="aspect-video w-full max-w-md object-cover"
          muted
          playsInline
        />
      </div>
    </div>
  )
}
