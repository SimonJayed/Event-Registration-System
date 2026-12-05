import { BrowserQRCodeReader, type IScannerControls } from '@zxing/browser'
import { useCallback, useEffect, useRef, useState } from 'react'
import { extractTicketCode, shouldSuppressDuplicateScan } from './qrScannerHelpers'
import { Icon } from './Icons'
import { Notice } from './States'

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

interface QrScannerProps {
  disabled?: boolean
  submitting?: boolean
  onScan: (ticketCode: string) => Promise<void>
}

export function QrScanner({ disabled = false, submitting = false, onScan }: QrScannerProps) {
  const videoRef = useRef<HTMLVideoElement>(null)
  const controlsRef = useRef<IScannerControls | null>(null)
  const lastScanRef = useRef<{ code: string; at: number } | null>(null)
  const busyRef = useRef(false)
  const submittingRef = useRef(submitting)
  const [active, setActive] = useState(false)
  const [starting, setStarting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    submittingRef.current = submitting
  }, [submitting])

  const stopTracks = useCallback(() => {
    controlsRef.current?.stop()
    controlsRef.current = null
    const video = videoRef.current
    if (video && video.srcObject instanceof MediaStream) {
      video.srcObject.getTracks().forEach((track) => track.stop())
      video.srcObject = null
    }
  }, [])

  const stopCamera = useCallback(() => {
    stopTracks()
    setActive(false)
    setStarting(false)
  }, [stopTracks])

  useEffect(() => {
    return () => {
      stopTracks()
    }
  }, [stopTracks])

  useEffect(() => {
    if (disabled) {
      stopTracks()
    }
  }, [disabled, stopTracks])

  async function startCamera() {
    if (disabled || active || starting) return
    if (!navigator.mediaDevices?.getUserMedia) {
      setError('Camera access is not supported in this browser. Use manual ticket-code entry.')
      return
    }
    if (!videoRef.current) {
      setError('Camera preview is not ready.')
      return
    }

    setError(null)
    setStarting(true)
    try {
      const reader = new BrowserQRCodeReader()
      const controls = await reader.decodeFromConstraints(
        { video: { facingMode: { ideal: 'environment' } } },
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
          } else if (decodeError && decodeError.name !== 'NotFoundException') {
            setError('Could not read the QR code. Hold it steady or use manual entry.')
          }
        },
      )
      controlsRef.current = controls
      setActive(true)
    } catch (cause) {
      stopCamera()
      setError(describeCameraError(cause))
    } finally {
      setStarting(false)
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
        {!active ? (
          <button
            className="button-secondary min-h-10"
            disabled={disabled || starting}
            onClick={() => void startCamera()}
            type="button"
          >
            <Icon name="camera" size={16} />
            {starting ? 'Starting camera' : 'Start camera'}
          </button>
        ) : (
          <button
            className="button-secondary min-h-10"
            onClick={stopCamera}
            type="button"
          >
            <Icon name="close" size={16} />
            Stop camera
          </button>
        )}
      </div>

      {error && (
        <div className="mt-4">
          <Notice tone="error">{error}</Notice>
        </div>
      )}

      <div className={active && !disabled ? 'mt-4 overflow-hidden rounded-lg border border-line bg-ink/5' : 'hidden'}>
        <video
          ref={videoRef}
          className="aspect-video w-full max-w-md object-cover"
          muted
          playsInline
        />
      </div>
    </div>
  )
}
